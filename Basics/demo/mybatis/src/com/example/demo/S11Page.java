package com.example.demo;

import com.example.entity.User;
import com.example.mapper.UserMapper;
import com.example.util.MyBatisUtil;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.session.SqlSession;

import java.util.List;

/** 第 11 节：分页。RowBounds 是内存分页，PageHelper 是物理分页（改写 SQL 加 limit） */
public class S11Page {

    public static void main(String[] args) {
        MyBatisUtil.initSchema();

        try (SqlSession session = MyBatisUtil.factory().openSession()) {
            UserMapper mapper = session.getMapper(UserMapper.class);

            MyBatisUtil.title("PageHelper：第 1 页，每页 2 条");
            PageHelper.startPage(1, 2);              // 只对紧随其后的第一条查询生效
            List<User> page1 = mapper.findAll();
            PageInfo<User> info = new PageInfo<>(page1);
            System.out.println("total = " + info.getTotal()
                    + ", pages = " + info.getPages()
                    + ", pageNum = " + info.getPageNum()
                    + ", hasNext = " + info.isHasNextPage());
            page1.forEach(u -> System.out.println("  " + u.getId() + " " + u.getUserName()));

            MyBatisUtil.title("PageHelper：第 2 页");
            PageHelper.startPage(2, 2);
            new PageInfo<>(mapper.findAll()).getList()
                    .forEach(u -> System.out.println("  " + u.getId() + " " + u.getUserName()));

            MyBatisUtil.title("startPage 只作用于下一条查询");
            PageHelper.startPage(1, 2);
            int first = mapper.findAll().size();     // 被分页
            int second = mapper.findAll().size();    // 没被分页
            System.out.println("第一次 " + first + " 条（分页生效），第二次 " + second + " 条（已失效）");

            MyBatisUtil.title("RowBounds：内存分页，大表不要用");
            List<User> rb = session.selectList("com.example.mapper.UserMapper.findAll",
                    null, new RowBounds(1, 2));
            System.out.println("取到 " + rb.size() + " 条，但数据库其实把全部行都返回了");
        }
    }
}
