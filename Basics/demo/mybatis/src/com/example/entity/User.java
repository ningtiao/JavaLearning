package com.example.entity;

import java.time.LocalDateTime;

/** 对应 t_user 表；注意 userName ↔ user_name 靠 mapUnderscoreToCamelCase 映射 */
public class User {
    private Long id;
    private String userName;
    private Integer age;
    private Long deptId;
    private LocalDateTime createTime;
    private Dept dept;          // 一对一关联（association）

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }

    public Integer getAge() { return age; }
    public void setAge(Integer age) { this.age = age; }

    public Long getDeptId() { return deptId; }
    public void setDeptId(Long deptId) { this.deptId = deptId; }

    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }

    public Dept getDept() { return dept; }
    public void setDept(Dept dept) { this.dept = dept; }

    @Override
    public String toString() {
        return "User{id=" + id + ", userName='" + userName + "', age=" + age
                + ", deptId=" + deptId
                + (createTime == null ? "" : ", createTime=" + createTime)
                + (dept == null ? "" : ", dept=" + dept)
                + "}";
    }
}
