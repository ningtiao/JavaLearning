package com.example.demo;

import com.example.entity.User;
import com.example.mapper.UserAnnoMapper;
import com.example.util.MyBatisUtil;
import org.apache.ibatis.session.SqlSession;

/** 第 8 节：注解方式的 CRUD */
public class S08Annotation {

    public static void main(String[] args) {
        MyBatisUtil.initSchema();

        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            UserAnnoMapper mapper = session.getMapper(UserAnnoMapper.class);

            MyBatisUtil.title("@Select");
            System.out.println(mapper.findById(2L));
            System.out.println("全表 " + mapper.findAll().size() + " 条");

            MyBatisUtil.title("@Insert + @Options(useGeneratedKeys)");
            User u = new User();
            u.setUserName("注解用户");
            u.setAge(26);
            u.setDeptId(2L);
            mapper.insert(u);
            System.out.println("回填主键 = " + u.getId());

            MyBatisUtil.title("@Update / @Delete");
            mapper.updateAge(u.getId(), 27);
            System.out.println(mapper.findById(u.getId()));
            System.out.println("删除行数 = " + mapper.deleteById(u.getId()));

            MyBatisUtil.title("@Results：注解版 resultMap");
            System.out.println(mapper.findByIdWithResults(3L));

            session.commit();
        }
    }
}
