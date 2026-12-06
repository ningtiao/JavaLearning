package com.example.demo;

import com.example.entity.User;
import com.example.mapper.UserMapper;
import com.example.util.MyBatisUtil;
import org.apache.ibatis.session.SqlSession;

import java.util.List;

/** 第 3 节：最小可用示例 —— 增删改查 + 主键回填 + 提交/回滚 */
public class S03Crud {

    public static void main(String[] args) {
        MyBatisUtil.initSchema();

        // openSession() 默认 autoCommit = false，写操作必须显式 commit
        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            UserMapper mapper = session.getMapper(UserMapper.class);

            MyBatisUtil.title("查询单条");
            System.out.println(mapper.findById(1L));
            System.out.println("不存在的 id → " + mapper.findById(999L));   // 返回 null，不抛异常

            MyBatisUtil.title("查询列表（param1 / param2 取值）");
            mapper.findByAgeRange(18, 60).forEach(System.out::println);

            MyBatisUtil.title("新增（useGeneratedKeys 回填主键）");
            User u = new User();
            u.setUserName("孙八");
            u.setAge(28);
            u.setDeptId(1L);
            System.out.println("insert 影响行数 = " + mapper.insert(u));
            System.out.println("回填的自增主键 = " + u.getId());

            MyBatisUtil.title("修改 / 删除");
            System.out.println("update 影响行数 = " + mapper.updateAge(u.getId(), 29));
            System.out.println("改完再查 → " + mapper.findById(u.getId()));
            System.out.println("delete 影响行数 = " + mapper.deleteById(u.getId()));
            System.out.println("删完再查 → " + mapper.findById(u.getId()));

            session.commit();
        }

        MyBatisUtil.title("忘记 commit 会怎样");
        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            session.getMapper(UserMapper.class).updateAge(1L, 100);
            // 故意不 commit，离开 try 块时 close() 会自动 rollback
        }
        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            System.out.println("新会话再查 id=1 → " + session.getMapper(UserMapper.class).findById(1L));
            System.out.println("age 还是 20，说明没提交的修改被回滚了");
        }

        MyBatisUtil.title("返回 Map（group by 统计）");
        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            List<?> rows = session.getMapper(UserMapper.class).countByDept();
            rows.forEach(System.out::println);
        }
    }
}
