package com.example.mapper;

import com.example.entity.Dept;

/** 第 6 节：一对多映射的两种写法 */
public interface DeptMapper {

    /** JOIN 一次查出来（推荐） */
    Dept findWithUsersByJoin(Long id);

    /** 嵌套 select：每个部门再发一次查询，列表场景会 N+1 */
    Dept findWithUsersByNested(Long id);
}
