package com.example.mapper;

import com.example.entity.User;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * XML 版 Mapper，SQL 在 resources/mapper/UserMapper.xml。
 * namespace 必须等于本接口的全限定名，方法名必须等于语句 id。
 */
public interface UserMapper {

    // ---- 第 3 节：基础 CRUD ----
    User findById(Long id);

    List<User> findByAgeRange(int min, int max);     // XML 里用 param1 / param2 取值

    int insert(User user);                            // useGeneratedKeys 回填主键

    int updateAge(@Param("id") Long id, @Param("age") Integer age);

    int deleteById(Long id);

    // ---- 第 4 节：#{} 与 ${} ----
    List<User> findByName(@Param("name") String name);        // #{}，安全
    List<User> findByNameUnsafe(@Param("name") String name);   // ${}，会被注入（反面教材）
    List<User> findOrderBy(@Param("column") String column);    // ${} 的合法用途：排序列

    // ---- 第 5 节：resultMap ----
    User findByIdWithResultMap(Long id);

    // ---- 第 6 节：关联查询 ----
    User findWithDept(Long id);
    List<User> findByDeptId(Long deptId);   // 供 DeptMapper 的嵌套查询使用

    // ---- 第 7 节：动态 SQL ----
    List<User> search(@Param("name") String name,
                      @Param("minAge") Integer minAge,
                      @Param("deptId") Long deptId);

    int updateSelective(User user);

    List<User> findByIds(@Param("ids") List<Long> ids);

    int batchInsert(@Param("list") List<User> users);

    List<User> findByType(@Param("type") int type);

    List<User> findAll();

    // ---- 返回 Map 的写法 ----
    List<Map<String, Object>> countByDept();
}
