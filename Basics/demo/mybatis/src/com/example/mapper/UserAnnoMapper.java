package com.example.mapper;

import com.example.entity.User;
import org.apache.ibatis.annotations.*;

import java.util.List;

/** 第 8 节：注解方式。简单单表 CRUD 用它，不用写 XML */
public interface UserAnnoMapper {

    @Select("select id, user_name, age, dept_id from t_user where id = #{id}")
    User findById(Long id);

    @Select("select id, user_name, age, dept_id from t_user order by id")
    List<User> findAll();

    @Insert("insert into t_user (user_name, age, dept_id) values (#{userName}, #{age}, #{deptId})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(User user);

    @Update("update t_user set age = #{age} where id = #{id}")
    int updateAge(@Param("id") Long id, @Param("age") Integer age);

    @Delete("delete from t_user where id = #{id}")
    int deleteById(Long id);

    /** 字段名和属性名差得多时，注解也能配 @Results */
    @Select("select id, user_name, age from t_user where id = #{id}")
    @Results({
            @Result(property = "id", column = "id", id = true),
            @Result(property = "userName", column = "user_name"),
            @Result(property = "age", column = "age")
    })
    User findByIdWithResults(Long id);
}
