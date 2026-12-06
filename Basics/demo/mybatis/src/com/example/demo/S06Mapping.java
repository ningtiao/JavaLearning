package com.example.demo;

import com.example.entity.Dept;
import com.example.entity.User;
import com.example.mapper.DeptMapper;
import com.example.mapper.UserMapper;
import com.example.util.MyBatisUtil;
import org.apache.ibatis.session.SqlSession;

/** 第 5、6 节：resultMap、一对一 association、一对多 collection */
public class S06Mapping {

    public static void main(String[] args) {
        MyBatisUtil.initSchema();

        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            UserMapper userMapper = session.getMapper(UserMapper.class);
            DeptMapper deptMapper = session.getMapper(DeptMapper.class);

            MyBatisUtil.title("第 5 节：显式 resultMap");
            System.out.println(userMapper.findByIdWithResultMap(1L));

            MyBatisUtil.title("第 6 节：一对一 association（JOIN 后列名起别名）");
            User u1 = userMapper.findWithDept(1L);
            System.out.println(u1 + " → 部门名 = " + u1.getDept().getName());

            User u5 = userMapper.findWithDept(5L);   // dept_id 为 null
            System.out.println("dept_id 为 null 时 → dept = " + u5.getDept());

            MyBatisUtil.title("第 6 节：一对多 collection（JOIN 写法）");
            Dept d1 = deptMapper.findWithUsersByJoin(1L);
            System.out.println(d1);
            d1.getUsers().forEach(u -> System.out.println("  " + u));

            Dept d3 = deptMapper.findWithUsersByJoin(3L);   // 空置部门
            System.out.println("没有员工的部门 → " + d3 + "，users = " + d3.getUsers());

            MyBatisUtil.title("第 6 节：一对多 collection（嵌套 select，会多发一条 SQL）");
            Dept d2 = deptMapper.findWithUsersByNested(2L);
            System.out.println(d2);
            d2.getUsers().forEach(u -> System.out.println("  " + u));
        }
    }
}
