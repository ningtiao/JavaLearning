import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 综合案例：学生成绩管理。
 * <p>
 * 把前面各节的要点用在一个完整的小系统里，重点体现四个工程习惯：
 * 1. 字段用 final List，构造时初始化，对外只返回不可变视图
 * 2. 增删改查都走方法，不把内部 List 暴露出去
 * 3. 查询统一返回 Optional 或空列表，不返回 null
 * 4. 排序用 Comparator 组合，不手写 compare
 */
public class StudentManagerDemo {

    // ============================================================ 领域模型
    /** record 自动有 equals/hashCode/toString，做值对象最合适 */
    record Student(long id, String name, String className, int score) {
        Student {
            Objects.requireNonNull(name, "name 不能为 null");
            Objects.requireNonNull(className, "className 不能为 null");
            if (score < 0 || score > 100) {
                throw new IllegalArgumentException("分数必须在 0~100：" + score);
            }
        }

        boolean passed() {
            return score >= 60;
        }

        String grade() {
            if (score >= 90) {
                return "A";
            } else if (score >= 80) {
                return "B";
            } else if (score >= 60) {
                return "C";
            }
            return "D";
        }

        @Override
        public String toString() {
            return String.format("%d %-4s %-6s %3d分 %s", id, name, className, score, grade());
        }
    }

    // ============================================================ 管理类
    static class StudentManager {
        /** final + 构造时初始化：引用不会被换掉 */
        private final List<Student> students = new ArrayList<>();

        // ------------------------------------------------------------ 增
        void add(Student s) {
            Objects.requireNonNull(s, "学生不能为 null");
            if (findById(s.id()).isPresent()) {        // 先查重
                throw new IllegalArgumentException("id 已存在：" + s.id());
            }
            students.add(s);
        }

        void addAll(List<Student> list) {
            list.forEach(this::add);                   // 复用单个 add 的校验逻辑
        }

        // ------------------------------------------------------------ 删
        /** 按 id 删除，返回是否删掉。用 removeIf 避免 remove 重载陷阱 */
        boolean removeById(long id) {
            return students.removeIf(s -> s.id() == id);
        }

        /** 批量删除不及格的，返回被删掉的学生 */
        List<Student> removeFailed() {
            List<Student> removed = students.stream()
                    .filter(s -> !s.passed())
                    .toList();                          // 先收集，再删，避免遍历中修改
            students.removeAll(removed);
            return removed;
        }

        // ------------------------------------------------------------ 改
        /** record 不可变，"改"的做法是替换整个元素 */
        boolean updateScore(long id, int newScore) {
            for (int i = 0; i < students.size(); i++) {
                Student old = students.get(i);
                if (old.id() == id) {
                    // set 不是结构性修改，不会触发 CME
                    students.set(i, new Student(old.id(), old.name(), old.className(), newScore));
                    return true;
                }
            }
            return false;
        }

        // ------------------------------------------------------------ 查
        /** 返回 Optional，让调用方必须处理"没找到" */
        Optional<Student> findById(long id) {
            return students.stream().filter(s -> s.id() == id).findFirst();
        }

        /** 找不到就返回空列表，绝不返回 null */
        List<Student> findByClass(String className) {
            return students.stream()
                    .filter(s -> className.equals(s.className()))
                    .toList();
        }

        /** 防御性返回：外部拿到的是不可变快照，改不了内部状态 */
        List<Student> getAll() {
            return List.copyOf(students);
        }

        int size() {
            return students.size();
        }

        // ------------------------------------------------------------ 排序
        /** 分数降序，同分按姓名升序；返回新列表，不动内部顺序 */
        List<Student> sortedByScore() {
            List<Student> copy = new ArrayList<>(students);
            copy.sort(Comparator.comparingInt(Student::score).reversed()
                    .thenComparing(Student::name));
            return copy;
        }

        /** 排行榜：前 N 名 */
        List<Student> topN(int n) {
            return students.stream()
                    .sorted(Comparator.comparingInt(Student::score).reversed())
                    .limit(n)
                    .toList();
        }

        // ------------------------------------------------------------ 统计
        Map<String, List<Student>> groupByClass() {
            return students.stream()
                    .collect(Collectors.groupingBy(Student::className,
                            LinkedHashMap::new,          // 保持插入顺序，输出稳定
                            Collectors.toList()));
        }

        Map<String, Double> avgScoreByClass() {
            return students.stream()
                    .collect(Collectors.groupingBy(Student::className,
                            LinkedHashMap::new,
                            Collectors.averagingInt(Student::score)));
        }

        Map<Boolean, List<String>> partitionByPassed() {
            return students.stream()
                    .collect(Collectors.partitioningBy(Student::passed,
                            Collectors.mapping(Student::name, Collectors.toList())));
        }

        // ------------------------------------------------------------ 分页
        List<Student> page(int pageNo, int pageSize) {
            List<Student> sorted = sortedByScore();
            int from = (pageNo - 1) * pageSize;
            if (from < 0 || from >= sorted.size()) {
                return List.of();                        // 越界返回空，不抛异常
            }
            int to = Math.min(from + pageSize, sorted.size());
            return new ArrayList<>(sorted.subList(from, to));  // 拷贝，不返回视图
        }
    }

    // ============================================================ 演示
    public static void main(String[] args) {
        StudentManager mgr = new StudentManager();
        mgr.addAll(List.of(
                new Student(1, "张三", "一班", 85),
                new Student(2, "李四", "一班", 92),
                new Student(3, "王五", "二班", 58),
                new Student(4, "赵六", "二班", 92),
                new Student(5, "孙七", "一班", 45),
                new Student(6, "周八", "三班", 78),
                new Student(7, "吴九", "三班", 100),
                new Student(8, "郑十", "二班", 66)));

        print("1. 全部学生（共 " + mgr.size() + " 人）", mgr.getAll());

        validation(mgr);
        queries(mgr);
        sorting(mgr);
        statistics(mgr);
        paging(mgr);
        modification(mgr);
        encapsulation(mgr);
    }

    private static void print(String title, List<Student> list) {
        System.out.println("=== " + title + " ===");
        if (list.isEmpty()) {
            System.out.println("  （无数据）");
        }
        list.forEach(s -> System.out.println("  " + s));
        System.out.println();
    }

    private static void validation(StudentManager mgr) {
        System.out.println("=== 2. 入参校验 ===");
        try {
            mgr.add(new Student(1, "重复id", "一班", 70));
        } catch (IllegalArgumentException e) {
            System.out.println("  添加重复 id -> IllegalArgumentException: " + e.getMessage());
        }
        try {
            new Student(99, "分数越界", "一班", 150);
        } catch (IllegalArgumentException e) {
            System.out.println("  分数 150    -> IllegalArgumentException: " + e.getMessage());
        }
        try {
            mgr.add(null);
        } catch (NullPointerException e) {
            System.out.println("  添加 null   -> NullPointerException: " + e.getMessage());
        }
        System.out.println("  record 的紧凑构造器是做校验的最佳位置：对象一旦存在就一定合法。\n");
    }

    private static void queries(StudentManager mgr) {
        System.out.println("=== 3. 查询：Optional 与空列表 ===");
        System.out.println("  findById(3)   -> " + mgr.findById(3).map(Student::name).orElse("未找到"));
        System.out.println("  findById(999) -> " + mgr.findById(999).map(Student::name).orElse("未找到"));
        System.out.println("  findById(999) 的原始返回值：" + mgr.findById(999));

        mgr.findById(7).ifPresent(s -> System.out.println("  ifPresent：找到了 " + s.name()));

        System.out.println("\n  findByClass(\"一班\")  -> " + mgr.findByClass("一班").size() + " 人");
        System.out.println("  findByClass(\"九班\")  -> " + mgr.findByClass("九班").size()
                + " 人，返回的是 " + mgr.findByClass("九班") + "，不是 null");
        System.out.println("  所以调用方可以直接遍历，不用先判空：");
        for (Student s : mgr.findByClass("九班")) {
            System.out.println("    " + s);          // 循环体执行 0 次
        }
        System.out.println("  （上面的循环执行了 0 次，没有 NPE）\n");
    }

    private static void sorting(StudentManager mgr) {
        print("4. 按分数降序（同分按姓名）", mgr.sortedByScore());
        print("5. 前 3 名", mgr.topN(3));

        System.out.println("=== 6. 内部顺序没被排序影响 ===");
        System.out.println("  getAll() 第一个还是：" + mgr.getAll().get(0));
        System.out.println("  因为 sortedByScore 排的是拷贝，不是内部列表\n");
    }

    private static void statistics(StudentManager mgr) {
        System.out.println("=== 7. 分组统计 ===");
        mgr.groupByClass().forEach((cls, list) ->
                System.out.println("  " + cls + "：" + list.size() + " 人 -> "
                        + list.stream().map(Student::name).collect(Collectors.joining("、"))));

        System.out.println("\n  各班平均分：");
        mgr.avgScoreByClass().forEach((cls, avg) ->
                System.out.printf("    %s: %.1f%n", cls, avg));

        System.out.println("\n  及格/不及格分区：");
        mgr.partitionByPassed().forEach((passed, names) ->
                System.out.println("    " + (passed ? "及格" : "不及格") + "：" + names));

        List<Student> all = mgr.getAll();
        var stats = all.stream().mapToInt(Student::score).summaryStatistics();
        System.out.printf("%n  整体：最高 %d，最低 %d，平均 %.2f，总分 %d，人数 %d%n",
                stats.getMax(), stats.getMin(), stats.getAverage(), stats.getSum(), stats.getCount());

        System.out.println("\n  按等级计数：" + all.stream()
                .collect(Collectors.groupingBy(Student::grade, java.util.TreeMap::new,
                        Collectors.counting())));

        System.out.println("  Collections 工具：max=" + Collections.max(all, Comparator.comparingInt(Student::score)).name()
                + "，min=" + Collections.min(all, Comparator.comparingInt(Student::score)).name());
        System.out.println();
    }

    private static void paging(StudentManager mgr) {
        System.out.println("=== 8. 分页（每页 3 条，按分数降序）===");
        int pageSize = 3;
        int totalPages = (mgr.size() + pageSize - 1) / pageSize;
        for (int p = 1; p <= totalPages + 1; p++) {
            List<Student> page = mgr.page(p, pageSize);
            System.out.println("  第 " + p + " 页（" + page.size() + " 条）"
                    + (page.isEmpty() ? "：空" : "："));
            page.forEach(s -> System.out.println("    " + s));
        }
        System.out.println("  最后一页用 Math.min 夹住 toIndex，超出页码返回空列表\n");
    }

    private static void modification(StudentManager mgr) {
        System.out.println("=== 9. 改与删 ===");
        System.out.println("  改分数前：" + mgr.findById(5).orElseThrow());
        mgr.updateScore(5, 61);
        System.out.println("  改分数后：" + mgr.findById(5).orElseThrow());
        System.out.println("  record 不可变，所以是 set(i, 新对象) 整体替换");
        System.out.println("  updateScore(999, 80) -> " + mgr.updateScore(999, 80) + "（id 不存在）");

        System.out.println("\n  删除 id=6：" + mgr.removeById(6) + "，剩 " + mgr.size() + " 人");
        System.out.println("  删除 id=6（再来一次）：" + mgr.removeById(6) + "（已经没有了）");
        System.out.println("  removeIf 的返回值就是「有没有删掉东西」，不用先 contains 判断");

        List<Student> failed = mgr.removeFailed();
        System.out.println("\n  清理不及格学生，删掉 " + failed.size() + " 人：" + failed);
        System.out.println("  剩余 " + mgr.size() + " 人，全部及格："
                + mgr.getAll().stream().allMatch(Student::passed));
        System.out.println("  实现要点：先 stream 收集要删的，再 removeAll；");
        System.out.println("  如果边遍历边删，就会抛 ConcurrentModificationException\n");
    }

    private static void encapsulation(StudentManager mgr) {
        System.out.println("=== 10. 封装：外部拿不到可变的内部列表 ===");
        List<Student> view = mgr.getAll();
        System.out.println("  getAll() 返回类型：" + view.getClass().getSimpleName());
        try {
            view.clear();
        } catch (UnsupportedOperationException e) {
            System.out.println("  外部调用 clear() -> UnsupportedOperationException");
        }
        System.out.println("  内部数据完好，仍有 " + mgr.size() + " 人");

        System.out.println("\n  如果 getAll() 写成 return students;（直接返回内部引用），");
        System.out.println("  外部一句 getAll().clear() 就能清空整个管理器 —— 封装彻底失效。");

        System.out.println("\n=== 这个案例用到的要点回顾 ===");
        System.out.println("  1 字段 private final List，构造时初始化");
        System.out.println("  2 对外返回 List.copyOf()，不暴露内部引用");
        System.out.println("  3 查询返回 Optional / 空列表，不返回 null");
        System.out.println("  4 按值删一律用 removeIf，避开 remove(int) 重载陷阱");
        System.out.println("  5 批量删先收集再 removeAll，不在遍历中修改");
        System.out.println("  6 排序排拷贝，不动内部顺序；Comparator 用组合而非手写 compare");
        System.out.println("  7 分页用 Math.min 夹 toIndex，并拷贝 subList 而不是返回视图");
        System.out.println("  8 元素类型用 record，白拿 equals/hashCode，contains/removeIf 才正确");
        System.out.println("  9 校验放在 record 的紧凑构造器里，对象一旦存在必然合法");
    }
}
