package com.example.demo;

import com.example.entity.User;
import com.example.mapper.UserMapper;
import com.example.util.MyBatisUtil;
import org.apache.ibatis.session.SqlSession;

import java.util.List;

/** 第 7 节：if / where / set / foreach / choose */
public class S07DynamicSql {

    public static void main(String[] args) {
        MyBatisUtil.initSchema();

        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            UserMapper mapper = session.getMapper(UserMapper.class);

            MyBatisUtil.title("<where> + <if>：条件全为空也不会生成 where");
            System.out.println("无条件 → " + mapper.search(null, null, null).size() + " 条");
            System.out.println("只给年龄 → " + mapper.search(null, 30, null).size() + " 条");
            System.out.println("名字 + 部门 → " + mapper.search("李", null, 1L));

            MyBatisUtil.title("<set>：选择性更新，只改传了值的字段");
            User patch = new User();
            patch.setId(1L);
            patch.setAge(21);                       // 只改年龄，不动 user_name
            System.out.println("影响行数 = " + mapper.updateSelective(patch));
            System.out.println(mapper.findById(1L));

            MyBatisUtil.title("<foreach>：in 查询");
            mapper.findByIds(List.of(1L, 3L, 5L)).forEach(System.out::println);

            MyBatisUtil.title("<foreach>：空集合会生成 in ()，必须在调用前判空");
            try {
                mapper.findByIds(List.of());
            } catch (Exception e) {
                System.out.println("报错了：" + rootCause(e));
            }

            MyBatisUtil.title("<foreach>：批量插入（一条 SQL 多组 values）");
            List<User> batch = List.of(newUser("批量A", 31), newUser("批量B", 32), newUser("批量C", 33));
            System.out.println("插入行数 = " + mapper.batchInsert(batch));

            MyBatisUtil.title("<choose>：只命中一个分支");
            System.out.println("type=1 未成年 → " + mapper.findByType(1));
            System.out.println("type=3 老年   → " + mapper.findByType(3));

            MyBatisUtil.title("<sql> + <include>：复用列清单");
            System.out.println("findAll 共 " + mapper.findAll().size() + " 条");

            session.commit();
        }
    }

    private static User newUser(String name, int age) {
        User u = new User();
        u.setUserName(name);
        u.setAge(age);
        u.setDeptId(1L);
        return u;
    }

    private static String rootCause(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t.getClass().getSimpleName() + ": " + t.getMessage();
    }
}
