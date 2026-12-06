package com.example.demo;

import com.example.entity.User;
import com.example.mapper.UserMapper;
import com.example.util.MyBatisUtil;
import org.apache.ibatis.session.SqlSession;

import java.util.List;
import java.util.Set;

/** 第 4 节：#{} 与 ${} —— 用一次真实注入说明为什么值参数必须用 #{} */
public class S04Params {

    /** ${} 唯一能接受的用法：白名单之外的列名直接拒掉 */
    private static final Set<String> SORTABLE = Set.of("age", "create_time", "id");

    public static void main(String[] args) {
        MyBatisUtil.initSchema();

        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            UserMapper mapper = session.getMapper(UserMapper.class);

            String evil = "x' or '1'='1";   // 攻击载荷

            MyBatisUtil.title("#{} 占位符：参数被当成一个普通字符串");
            List<User> safe = mapper.findByName(evil);
            System.out.println("命中 " + safe.size() + " 条（注入失败，正确）");

            MyBatisUtil.title("${} 拼接：SQL 结构被改写");
            List<User> unsafe = mapper.findByNameUnsafe(evil);
            System.out.println("命中 " + unsafe.size() + " 条（整张表被拖走）");
            unsafe.forEach(System.out::println);

            MyBatisUtil.title("${} 的合法用途：动态排序列 + 白名单");
            System.out.println("order by age desc：");
            listOrderBy(mapper, "age").forEach(System.out::println);
            try {
                listOrderBy(mapper, "age; drop table t_user");
            } catch (IllegalArgumentException e) {
                System.out.println("白名单拦住了：" + e.getMessage());
            }

            MyBatisUtil.title("模糊查询：concat('%', #{name}, '%')，不要写 '%${name}%'");
            mapper.search("三", null, null).forEach(System.out::println);
        }
    }

    private static List<User> listOrderBy(UserMapper mapper, String column) {
        if (!SORTABLE.contains(column)) {
            throw new IllegalArgumentException("非法排序字段: " + column);
        }
        return mapper.findOrderBy(column);
    }
}
