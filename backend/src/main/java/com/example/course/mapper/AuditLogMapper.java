package com.example.course.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.course.entity.AuditLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 审计日志 Mapper：查询用 LambdaQueryWrapper 拼条件，无需自定义 SQL。
 */
@Mapper
public interface AuditLogMapper extends BaseMapper<AuditLog> {
}
