package com.example.course.dto;

import com.example.course.entity.Course;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 课程对外视图：课程基本信息 + 上课时间安排。
 *
 * <p>学生选课前必须能看到上课时间，否则只能在冲突被拒时才知道两门课撞车，
 * 因此列表接口统一返回时间安排，而不是只返回课程表字段。
 */
@Data
public class CourseView {

    private Long id;

    private String courseCode;

    /** 开课学期 */
    private String term;

    private String name;

    private String teacher;

    /** 已绑定的授课教师账号 ID，未绑定为 null */
    private Long teacherId;

    private String department;

    private BigDecimal credit;

    private Integer capacity;

    private Integer selectedCount;

    private Integer status;

    /** 上课时间安排，可能为空（如纯线上课程） */
    private List<ScheduleView> schedules = new ArrayList<>();

    /** 先修课程，选课前即可看到，避免选完才被拒 */
    private List<PrerequisiteView> prerequisites = new ArrayList<>();

    /**
     * 是否为重修：该课程编号此前已有成绩记录。
     *
     * <p>只在「我的已选课程」接口填充；课程列表 / 教务端保持 {@code null} 且不下发该字段，
     * 避免课程列表为了一个标记多查一次成绩表。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean retake;

    public static CourseView from(Course course, List<ScheduleView> schedules,
                                  List<PrerequisiteView> prerequisites) {
        CourseView view = new CourseView();
        view.setId(course.getId());
        view.setCourseCode(course.getCourseCode());
        view.setTerm(course.getTerm());
        view.setName(course.getName());
        view.setTeacher(course.getTeacher());
        view.setTeacherId(course.getTeacherId());
        view.setDepartment(course.getDepartment());
        view.setCredit(course.getCredit());
        view.setCapacity(course.getCapacity());
        view.setSelectedCount(course.getSelectedCount());
        view.setStatus(course.getStatus());
        view.setSchedules(schedules == null ? new ArrayList<>() : schedules);
        view.setPrerequisites(prerequisites == null ? new ArrayList<>() : prerequisites);
        return view;
    }
}
