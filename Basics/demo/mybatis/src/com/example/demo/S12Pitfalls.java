package com.example.demo;

import com.example.entity.User;
import com.example.mapper.BrokenMapper;
import com.example.mapper.UserMapper;
import com.example.util.MyBatisUtil;
import org.apache.ibatis.session.SqlSession;

import java.util.List;

/** 第 12 节：几个一定会遇到的坑，这里让它们真的报出来 */
public class S12Pitfalls {

    public static void main(String[] args) {
        MyBatisUtil.initSchema();

        MyBatisUtil.title("坑 2：Invalid bound statement —— 接口方法在 XML 里没有对应语句");
        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            session.getMapper(BrokenMapper.class).findById(1L);
        } catch (Exception e) {
            System.out.println(e.getClass().getSimpleName() + ": "
                    + lineContaining(e.getMessage(), "Invalid bound statement"));
            System.out.println("→ 检查三件事：namespace == 接口全限定名、方法名 == 语句 id、XML 是否被打包进 classes");
        }

        MyBatisUtil.title("坑 5：insert 不写 useGeneratedKeys，拿不到主键");
        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            UserMapper mapper = session.getMapper(UserMapper.class);
            User u = new User();
            u.setUserName("无主键回填");
            u.setAge(30);
            mapper.batchInsert(List.of(u));      // batchInsert 没配 useGeneratedKeys
            System.out.println("批量插入后 u.getId() = " + u.getId() + "（null，批量插入拿不到自增主键）");
            session.rollback();
        }

        MyBatisUtil.title("坑 7：foreach 传空集合 → in ()");
        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            session.getMapper(UserMapper.class).findByIds(List.of());
        } catch (Exception e) {
            System.out.println("语法错误：" + rootCause(e));
            System.out.println("→ 调用前判空：if (ids == null || ids.isEmpty()) return List.of();");
        }

        MyBatisUtil.title("坑 4：SqlSession 不是线程安全的");
        System.out.println("它持有一个 Connection 和一级缓存，必须一个请求/方法一个实例，");
        System.out.println("不能做成单例给多线程共用（Spring 注入的 SqlSessionTemplate 是线程安全的代理，另一回事）。");

        MyBatisUtil.title("坑 9：不加 @Param 时参数名的真实情况");
        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            // findByAgeRange(int, int) 没加 @Param，XML 里只能写 param1 / param2
            System.out.println("用 param1/param2 可以取到：" +
                    session.getMapper(UserMapper.class).findByAgeRange(18, 60).size() + " 条");
            System.out.println("→ 多参数一律加 @Param，别依赖编译器保留参数名");
        }
    }

    private static String firstLine(String s) {
        int i = s.indexOf('\n');
        return i < 0 ? s : s.substring(0, i);
    }

    /** 异常消息是多行的，挑出真正有信息量的那一行 */
    private static String lineContaining(String message, String keyword) {
        for (String line : String.valueOf(message).split("\n")) {
            if (line.contains(keyword)) {
                return line.trim();
            }
        }
        return firstLine(String.valueOf(message));
    }

    private static String rootCause(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t.getClass().getSimpleName() + ": " + firstLine(String.valueOf(t.getMessage()));
    }
}
