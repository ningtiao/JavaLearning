import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * 语法与对象模型：五个最容易“想当然”的知识点。
 * 运行：java GrammarDemo.java
 */
public class GrammarDemo {
    public static void main(String[] args) {
        valuePass();
        initOrder();
        dispatch();
        equalsHashCode();
        syntaxTraps();
    }

    static void section(String title) {
        System.out.println("\n===== " + title + " =====");
    }

    // ---------- 1. 值传递 ----------
    static void valuePass() {
        section("1. 值传递");

        int x = 1;
        modifyInt(x);
        System.out.println("int 传入后: " + x);

        int[] a = {1, 2};
        modifyArray(a);
        System.out.println("数组元素被改: " + a[0]);

        int[] b = {1, 2};
        reassignArray(b);
        System.out.println("数组重新赋值后: " + b[0]);

        String s = "hi";
        modifyString(s);
        System.out.println("String 传入后: " + s);

        StringBuilder sb = new StringBuilder("hi");
        modifyBuilder(sb);
        System.out.println("StringBuilder 传入后: " + sb);
    }

    static void modifyInt(int v) { v = 99; }
    static void modifyArray(int[] arr) { arr[0] = 99; }
    static void reassignArray(int[] arr) { arr = new int[]{7, 7}; }
    static void modifyString(String v) { v = "changed"; }
    static void modifyBuilder(StringBuilder v) { v.append("!"); }

    // ---------- 2. 初始化顺序 ----------
    static void initOrder() {
        section("2. 初始化顺序");
        new Child();
    }

    static class Parent {
        static { System.out.println("1 父类静态块"); }
        static int sp = init("2 父类静态字段");
        int ip = init("5 父类实例字段");
        { System.out.println("6 父类实例块"); }
        Parent() { System.out.println("7 父类构造器"); }
    }

    static class Child extends Parent {
        static { System.out.println("3 子类静态块"); }
        static int sc = init("4 子类静态字段");
        int ic = init("8 子类实例字段");
        { System.out.println("9 子类实例块"); }
        Child() { System.out.println("10 子类构造器"); }
    }

    static int init(String label) {
        System.out.println(label);
        return 0;
    }

    // ---------- 3. 多态 ----------
    static void dispatch() {
        section("3. 多态");

        Animal a = new Dog();
        a.speak();                       // 运行看右边
        System.out.println("字段 a.name = " + a.name);   // 字段不参与多态
        System.out.println("((Dog) a).name = " + ((Dog) a).name);
        a.staticMethod();                // static 不参与多态
        a.callSpeak();                   // 父类方法里调用的仍是子类实现

        overload(a);                     // 编译看左边
        overload(new Dog());

        new Sub();                       // 构造器里调用可重写方法
    }

    static class Animal {
        String name = "animal";
        void speak() { System.out.println("Animal.speak()"); }
        static void staticMethod() { System.out.println("Animal.staticMethod()"); }
        void callSpeak() { speak(); }
    }

    static class Dog extends Animal {
        String name = "dog";
        @Override void speak() { System.out.println("Dog.speak()"); }
        static void staticMethod() { System.out.println("Dog.staticMethod()"); }
    }

    static void overload(Animal a) { System.out.println("overload(Animal)"); }
    static void overload(Dog d) { System.out.println("overload(Dog)"); }

    static class Base {
        Base() { init(); }
        void init() { System.out.println("Base.init()"); }
    }

    static class Sub extends Base {
        int x = 10;
        @Override void init() { System.out.println("Sub.init(), x=" + x); }
    }

    // ---------- 4. equals / hashCode ----------
    static void equalsHashCode() {
        section("4. equals / hashCode");

        User u1 = new User("1", "张三");
        User u2 = new User("1", "李四");
        System.out.println("u1.equals(u2) = " + u1.equals(u2));
        System.out.println("u1 == u2      = " + (u1 == u2));

        Set<User> users = new HashSet<>();
        users.add(u1);
        users.add(u2);
        System.out.println("HashSet<User>.size() = " + users.size());

        Set<BadUser> badUsers = new HashSet<>();
        badUsers.add(new BadUser("1"));
        badUsers.add(new BadUser("1"));
        System.out.println("HashSet<BadUser>.size() = " + badUsers.size());

        record Point(int x, int y) { }
        Point p1 = new Point(1, 2);
        Point p2 = new Point(1, 2);
        System.out.println("record equals = " + p1.equals(p2)
                + ", hash 相同 = " + (p1.hashCode() == p2.hashCode())
                + ", toString = " + p1);
    }

    static class User {
        final String id;
        final String name;

        User(String id, String name) {
            this.id = id;
            this.name = name;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof User u)) return false;
            return id.equals(u.id);
        }

        @Override
        public int hashCode() {
            return Objects.hash(id);
        }
    }

    static class BadUser {
        final String id;

        BadUser(String id) { this.id = id; }

        @Override
        public boolean equals(Object o) {
            return o instanceof BadUser b && id.equals(b.id);
        }
        // 故意不重写 hashCode
    }

    // ---------- 5. 语法陷阱 ----------
    static void syntaxTraps() {
        section("5. 语法陷阱");

        System.out.println("0.1 + 0.2 = " + (0.1 + 0.2));
        System.out.println("0.1 + 0.2 == 0.3 -> " + (0.1 + 0.2 == 0.3));
        System.out.println("BigDecimal = " + new BigDecimal("0.1").add(new BigDecimal("0.2")));

        System.out.println("Integer.MAX_VALUE + 1 = " + (Integer.MAX_VALUE + 1));
        System.out.println("(byte) 128 = " + (byte) 128);
        System.out.println("1 / 2 = " + (1 / 2) + ", 1.0 / 2 = " + (1.0 / 2));

        System.out.println("\"a\" + 1 + 2 = " + ("a" + 1 + 2));
        System.out.println("1 + 2 + \"a\" = " + (1 + 2 + "a"));
        char c = 'A' + 1;
        System.out.println("'A' + 1 = " + c);

        int i = 1;
        System.out.println("i++ + ++i = " + (i++ + ++i) + ", i = " + i);

        int day = 3;
        String type = switch (day) {
            case 1, 2, 3, 4, 5 -> "工作日";
            case 6, 7 -> "周末";
            default -> "非法";
        };
        System.out.println("switch 表达式 = " + type);

        var list = new java.util.ArrayList<String>();
        list.add("x");
        System.out.println("var 推断为 " + list.getClass().getSimpleName());

        Object[] arr = new String[1];
        try {
            arr[0] = 1;
        } catch (ArrayStoreException e) {
            System.out.println("数组协变: ArrayStoreException");
        }

        String s1 = "java";
        String s2 = "java";
        String s3 = new String("java");
        System.out.println("s1==s2: " + (s1 == s2) + ", s1==s3: " + (s1 == s3)
                + ", equals: " + s1.equals(s3));

        Integer i1 = 127, i2 = 127, i3 = 128, i4 = 128;
        System.out.println("127==127: " + (i1 == i2) + ", 128==128: " + (i3 == i4));
    }
}
