package com.example.mapper;

import com.example.entity.User;
import org.apache.ibatis.annotations.Param;

/** 第 9 节：开了二级缓存（namespace 级）的 Mapper */
public interface CachedUserMapper {

    User findById(Long id);

    int updateAge(@Param("id") Long id, @Param("age") Integer age);
}
