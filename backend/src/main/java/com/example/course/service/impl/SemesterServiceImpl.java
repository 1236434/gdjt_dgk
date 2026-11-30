package com.example.course.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.course.common.AuditAction;
import com.example.course.common.BusinessException;
import com.example.course.common.ResultCode;
import com.example.course.dto.SemesterFormRequest;
import com.example.course.dto.SemesterUpdateRequest;
import com.example.course.dto.SemesterView;
import com.example.course.entity.Semester;
import com.example.course.mapper.CourseMapper;
import com.example.course.mapper.SemesterMapper;
import com.example.course.service.AuditService;
import com.example.course.service.SemesterService;
import com.example.course.support.TermClock;
import com.example.course.support.TermFormat;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SemesterServiceImpl implements SemesterService {

    private static final String TARGET_TYPE = "SEMESTER";

    private final SemesterMapper semesterMapper;
    private final CourseMapper courseMapper;
    private final TermClock termClock;
    private final AuditService auditService;

    /**
     * 启动时把「当前学期」对齐到库里。
     *
     * <p>优先级：字典里标记为当前的 → 配置里指定的（表空时插入一条并标记）→ 字典里最大的学期。
     * 整个方法吞掉异常：老库可能还没执行 v7 迁移，学期表不存在不应该让应用起不来，
     * 这时当前学期沿用配置值，功能与升级前完全一致。
     */
    @PostConstruct
    void bootstrap() {
        String fallback = termClock.current();
        try {
            Semester marked = findMarked();
            if (marked != null && TermFormat.isValid(marked.getTerm())) {
                termClock.set(marked.getTerm());
                return;
            }
            if (semesterMapper.selectCount(null) == 0) {
                Semester seeded = new Semester();
                seeded.setTerm(fallback);
                seeded.setName(TermFormat.display(fallback));
                seeded.setIsCurrent(true);
                semesterMapper.insert(seeded);
                log.info("学期字典为空，已按配置把 {} 播种为当前学期", fallback);
                return;
            }
            // 字典非空但没有「当前」标记：优先认可配置值，否则退到最新学期
            String resolved = semesterMapper.selectById(fallback) != null
                    ? fallback
                    : latestTerm();
            if (resolved != null) {
                markCurrent(resolved);
                termClock.set(resolved);
                log.info("学期字典里没有当前学期标记，已把 {} 设为当前学期", resolved);
            }
        } catch (Exception e) {
            log.warn("学期字典不可用（是否还没执行 database/migration/2026-11-30-v7-semester.sql？），"
                    + "当前学期沿用配置值 {}：{}", fallback, e.getMessage());
        }
    }

    @Override
    public List<SemesterView> list() {
        String current = termClock.current();
        // 当前学期排第一，其后按学期倒序；LinkedHashSet 顺手做去重
        LinkedHashSet<String> terms = new LinkedHashSet<>();
        terms.add(current);
        Map<String, Semester> registered = new LinkedHashMap<>();
        try {
            for (Semester row : semesterMapper.selectList(new LambdaQueryWrapper<Semester>()
                    .orderByDesc(Semester::getTerm))) {
                registered.put(row.getTerm(), row);
                terms.add(row.getTerm());
            }
        } catch (Exception e) {
            log.debug("学期字典不可用，学期列表退回课程表中的学期", e);
        }
        try {
            // 课程里出现过、但字典没登记的学期也要下发，否则教务端下拉里选不到这些历史学期
            terms.addAll(courseMapper.selectTerms());
        } catch (Exception e) {
            log.debug("读取课程学期失败", e);
        }
        List<SemesterView> views = new ArrayList<>(terms.size());
        for (String term : terms) {
            views.add(SemesterView.from(registered.get(term), term, current));
        }
        return views;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SemesterView create(SemesterFormRequest request) {
        String term = TermFormat.requireValid(request.getTerm());
        if (semesterMapper.selectById(term) != null) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(), "学期「" + term + "」已存在");
        }
        validateRange(request.getStartDate(), request.getEndDate());
        Semester entity = new Semester();
        entity.setTerm(term);
        entity.setName(resolveName(request.getName(), term));
        entity.setStartDate(request.getStartDate());
        entity.setEndDate(request.getEndDate());
        entity.setIsCurrent(false);
        semesterMapper.insert(entity);
        auditService.record(AuditAction.SEMESTER_CREATE, TARGET_TYPE, null,
                "新增学期 " + term);
        return SemesterView.from(entity, term, termClock.current());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SemesterView update(String term, SemesterUpdateRequest request) {
        String key = TermFormat.requireValid(term);
        validateRange(request.getStartDate(), request.getEndDate());
        Semester existing = semesterMapper.selectById(key);
        boolean fresh = existing == null;
        if (fresh) {
            // 列表里能看到「只在课程表里出现」的学期，点编辑时把它正式登记下来，而不是报 404
            existing = new Semester();
            existing.setTerm(key);
            existing.setIsCurrent(false);
        }
        existing.setName(resolveName(request.getName(), key));
        existing.setStartDate(request.getStartDate());
        existing.setEndDate(request.getEndDate());
        if (fresh) {
            semesterMapper.insert(existing);
        } else {
            semesterMapper.updateById(existing);
        }
        auditService.record(AuditAction.SEMESTER_UPDATE, TARGET_TYPE, null,
                (fresh ? "登记并设置学期 " : "修改学期 ") + key + " 的名称或起止日期");
        return SemesterView.from(existing, key, termClock.current());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SemesterView setCurrent(String term) {
        String key = TermFormat.requireValid(term);
        Semester existing = requireExisting(key);
        String previous = termClock.current();
        if (key.equals(previous)) {
            // 重复点「设为当前」不该报错，直接返回当前状态
            return SemesterView.from(existing, key, previous);
        }
        markCurrent(key);
        termClock.set(key);
        auditService.record(AuditAction.SEMESTER_SWITCH, TARGET_TYPE, null,
                "当前学期由 " + previous + " 切换为 " + key);
        log.info("当前学期切换：{} -> {}", previous, key);
        existing.setIsCurrent(true);
        return SemesterView.from(existing, key, key);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String term) {
        String key = TermFormat.requireValid(term);
        if (key.equals(termClock.current())) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "「" + key + "」是当前学期，请先把其它学期设为当前学期再删除");
        }
        long courses = semesterMapper.countCoursesIncludingDeleted(key);
        if (courses > 0) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "该学期下还有 " + courses + " 门课程（含已删除），不能删除学期");
        }
        long grades = semesterMapper.countGrades(key);
        if (grades > 0) {
            throw new BusinessException(ResultCode.CONFLICT.getCode(),
                    "该学期下还有 " + grades + " 条成绩记录，不能删除学期");
        }
        if (semesterMapper.selectById(key) == null) {
            // 只在课程表里出现过的学期可能连字典行都没有，此时已经「删干净」了，直接成功
            return;
        }
        semesterMapper.deleteById(key);
        auditService.record(AuditAction.SEMESTER_DELETE, TARGET_TYPE, null, "删除学期 " + key);
    }

    @Override
    public String currentTerm() {
        return termClock.current();
    }

    // ------------------------------------------------------------------ 内部

    private Semester findMarked() {
        List<Semester> rows = semesterMapper.selectList(new LambdaQueryWrapper<Semester>()
                .eq(Semester::getIsCurrent, true)
                .orderByDesc(Semester::getTerm)
                .last("LIMIT 1"));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private String latestTerm() {
        List<Semester> rows = semesterMapper.selectList(new LambdaQueryWrapper<Semester>()
                .orderByDesc(Semester::getTerm)
                .last("LIMIT 1"));
        return rows.isEmpty() ? null : rows.get(0).getTerm();
    }

    /**
     * 先把其余行置 0 再置目标行 1：顺序反过来的话，中间会短暂出现两个当前学期。
     */
    private void markCurrent(String term) {
        semesterMapper.update(null, new LambdaUpdateWrapper<Semester>()
                .set(Semester::getIsCurrent, false)
                .ne(Semester::getTerm, term));
        semesterMapper.update(null, new LambdaUpdateWrapper<Semester>()
                .set(Semester::getIsCurrent, true)
                .eq(Semester::getTerm, term));
    }

    private Semester requireExisting(String term) {
        Semester existing = semesterMapper.selectById(term);
        if (existing == null) {
            throw new BusinessException(ResultCode.NOT_FOUND.getCode(),
                    "学期「" + term + "」不在学期字典里，请先在学期管理里新增");
        }
        return existing;
    }

    private String resolveName(String name, String term) {
        return StringUtils.hasText(name) ? name.trim() : TermFormat.display(term);
    }

    private void validateRange(LocalDate start, LocalDate end) {
        if (start != null && end != null && start.isAfter(end)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "学期开始日期不能晚于结束日期");
        }
    }
}
