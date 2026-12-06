package com.example.demo;

import com.example.entity.User;
import com.example.mapper.CachedUserMapper;
import com.example.mapper.UserMapper;
import com.example.util.MyBatisUtil;
import org.apache.ibatis.session.SqlSession;

/**
 * 第 9 节：一级缓存 / 二级缓存
 * 判断「是否命中缓存」的办法：命中时返回的是缓存里的同一个对象，用 == 就能看出来。
 */
public class S09Cache {

    public static void main(String[] args) {
        MyBatisUtil.initSchema();

        MyBatisUtil.title("一级缓存：同一个 SqlSession 内，第二次查不发 SQL");
        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            UserMapper mapper = session.getMapper(UserMapper.class);
            User a = mapper.findById(1L);
            User b = mapper.findById(1L);
            System.out.println("a == b ? " + (a == b) + "（true 表示命中一级缓存）");

            mapper.updateAge(2L, 36);    // 写操作会清空整个一级缓存
            User c = mapper.findById(1L);
            System.out.println("update 之后 a == c ? " + (a == c) + "（false 表示缓存已被清空）");

            session.clearCache();        // 也可以手动清
            System.out.println("clearCache 之后 c == findById(1) ? " + (c == mapper.findById(1L)));
            session.rollback();
        }

        MyBatisUtil.title("一级缓存不跨 SqlSession");
        User x, y;
        try (SqlSession s1 = MyBatisUtil.factory().openSession()) {
            x = s1.getMapper(UserMapper.class).findById(1L);
        }
        try (SqlSession s2 = MyBatisUtil.factory().openSession()) {
            y = s2.getMapper(UserMapper.class).findById(1L);
        }
        System.out.println("x == y ? " + (x == y) + "（false：换会话就重新查库）");

        MyBatisUtil.title("二级缓存：跨 SqlSession 共享（Mapper 里写了 <cache/>）");
        User p, q;
        try (SqlSession s1 = MyBatisUtil.factory().openSession()) {
            p = s1.getMapper(CachedUserMapper.class).findById(1L);
            // 关键：二级缓存在 commit/close 时才真正写入
        }
        try (SqlSession s2 = MyBatisUtil.factory().openSession()) {
            q = s2.getMapper(CachedUserMapper.class).findById(1L);
        }
        System.out.println("p == q ? " + (p == q) + "（true：命中二级缓存）");

        try (SqlSession s3 = MyBatisUtil.factory().openSession()) {
            s3.getMapper(CachedUserMapper.class).updateAge(1L, 22);
            s3.commit();                 // 写操作 + 提交 → 清掉本 namespace 的二级缓存
        }
        try (SqlSession s4 = MyBatisUtil.factory().openSession()) {
            User r = s4.getMapper(CachedUserMapper.class).findById(1L);
            System.out.println("更新后 p == r ? " + (p == r) + "，重新查到 age = " + r.getAge());
        }

        System.out.println();
        System.out.println("注意：二级缓存只按 namespace 失效。如果别的 Mapper 改了 t_user，");
        System.out.println("这里的缓存不会失效 —— 这就是生产环境一般不用它的原因。");
    }
}
