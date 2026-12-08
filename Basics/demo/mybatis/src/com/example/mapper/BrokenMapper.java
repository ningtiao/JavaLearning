package com.example.mapper;

import com.example.entity.User;

/**
 * 第 12 节坑 2 的现场：这个接口注册了，但没有任何 XML / 注解提供 SQL。
 * 调它的方法会抛 BindingException: Invalid bound statement (not found)。
 */
public interface BrokenMapper {

    User findById(Long id);
}
