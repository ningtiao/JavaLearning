package com.example.entity;

import java.util.List;

/** 对应 t_dept 表 */
public class Dept {
    private Long id;
    private String name;
    private List<User> users;   // 一对多关联（collection）

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public List<User> getUsers() { return users; }
    public void setUsers(List<User> users) { this.users = users; }

    @Override
    public String toString() {
        return "Dept{id=" + id + ", name='" + name + "'"
                + (users == null ? "" : ", users=" + users.size() + "人")
                + "}";
    }
}
