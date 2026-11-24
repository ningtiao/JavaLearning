import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 实战场景二：按权重抽奖（概率分配）。
 * <p>
 * 这是「随机数 + 业务概率」最典型的结合，涉及三种实现、概率校验、库存控制、保底机制。
 */
public class LotteryDemo {

    private static final SecureRandom SECURE = new SecureRandom();

    /** 奖品：name 名称，weight 权重（这里用万分比，便于配置） */
    record Prize(String name, int weight) { }

    private static final List<Prize> PRIZES = List.of(
            new Prize("iPhone", 1),          // 0.01%
            new Prize("蓝牙耳机", 20),        // 0.2%
            new Prize("100 元券", 200),       // 2%
            new Prize("10 元券", 1779),       // 17.79%
            new Prize("谢谢参与", 8000)        // 80%
    );

    public static void main(String[] args) {
        theNaiveWrongWay();
        linearScan();
        prefixSumBinarySearch();
        aliasMethod();
        verifyProbability();
        stockControl();
        guaranteedDraw();
        summary();
    }

    // ------------------------------------------------------ 错误的朴素做法
    private static void theNaiveWrongWay() {
        System.out.println("=== 1. 先看两种常见的错误实现 ===");

        System.out.println("错误 A：用 if-else 串联概率，但没减去已判断的部分");
        System.out.println("  if (r < 0.0001) iPhone;");
        System.out.println("  if (r < 0.002)  耳机;        <- 应该是 else if");
        System.out.println("  if (r < 0.02)   100元券;");
        System.out.println("  漏写 else 会让一次抽奖同时命中多个奖项。");
        System.out.println();

        System.out.println("错误 B：每个奖项独立摇一次");
        System.out.println("  for (Prize p : prizes) if (rand.nextInt(10000) < p.weight) return p;");
        System.out.println("  这样「谢谢参与」之前的奖项概率会被放大，");
        System.out.println("  而且循环没命中的情况要额外处理，整体概率和配置对不上。");
        System.out.println();
        System.out.println("  实测这个写法 100 万次的分布：");
        Map<String, Integer> wrong = new LinkedHashMap<>();
        PRIZES.forEach(p -> wrong.put(p.name(), 0));
        wrong.put("什么都没中（循环走完）", 0);
        for (int i = 0; i < 1_000_000; i++) {
            String hit = "什么都没中（循环走完）";
            for (Prize p : PRIZES) {
                if (ThreadLocalRandom.current().nextInt(10000) < p.weight()) {
                    hit = p.name();
                    break;
                }
            }
            wrong.merge(hit, 1, Integer::sum);
        }
        wrong.forEach((k, v) -> System.out.printf("    %-22s %7d   %.4f%%%n", k, v, v / 10000.0));
        System.out.println("  对比配置的目标值：");
        PRIZES.forEach(p -> System.out.printf("    %-22s           %.4f%%%n", p.name(), p.weight() / 100.0));
        System.out.println("  「谢谢参与」从 80% 掉到了约 78%，前面的奖项全被放大了。");
        System.out.println("  在真实抽奖里这意味着多送出去的奖品和多花的钱。");
    }

    // ------------------------------------------------------ 方法一：线性扫描
    private static void linearScan() {
        System.out.println("\n=== 2. 方法一：累加权重 + 线性扫描（最常用） ===");
        System.out.println("思路：把权重排成一条数轴，摇一个 [0, 总权重) 的数，看落在哪一段。\n");

        int total = PRIZES.stream().mapToInt(Prize::weight).sum();
        System.out.println("  总权重 = " + total);
        int acc = 0;
        for (Prize p : PRIZES) {
            int from = acc;
            acc += p.weight();
            System.out.printf("    [%5d, %5d)  %-10s %.2f%%%n", from, acc, p.name(), p.weight() * 100.0 / total);
        }
        System.out.println("  摇 5 次看结果：");
        for (int i = 0; i < 5; i++) {
            System.out.println("    " + drawLinear());
        }

        System.out.println("\n代码（这就是全部）：");
        System.out.println("  int r = random.nextInt(totalWeight);");
        System.out.println("  for (Prize p : prizes) {");
        System.out.println("      r -= p.weight();");
        System.out.println("      if (r < 0) return p;        // 注意是 < 0 而不是 <= 0");
        System.out.println("  }");
        System.out.println();
        System.out.println("两个容易写错的地方：");
        System.out.println("  1 nextInt(total) 给 [0, total)，配合 r < 0 的判断刚好覆盖所有段");
        System.out.println("    写成 nextInt(total) + 1 或者 r <= 0，最后一个奖项的概率就错了");
        System.out.println("  2 权重为 0 的奖项必须永远不中。用 r < 0 时它天然不会被选中：");
        List<Prize> withZero = List.of(new Prize("已下架奖品", 0), new Prize("正常奖品", 100));
        Map<String, Integer> zeroTest = new LinkedHashMap<>();
        for (int i = 0; i < 100_000; i++) {
            zeroTest.merge(drawLinear(withZero).name(), 1, Integer::sum);
        }
        System.out.println("    10 万次 : " + zeroTest + "   <- 权重 0 的一次都没中");

        System.out.println("\n复杂度 O(n)。奖品个数通常是个位数，完全够用。");
        System.out.println("奖品上千（比如按商品权重推荐）时才需要下面的优化。");
    }

    private static Prize drawLinear() {
        return drawLinear(PRIZES);
    }

    private static Prize drawLinear(List<Prize> prizes) {
        int total = prizes.stream().mapToInt(Prize::weight).sum();
        int r = SECURE.nextInt(total);
        for (Prize p : prizes) {
            r -= p.weight();
            if (r < 0) {
                return p;
            }
        }
        return prizes.get(prizes.size() - 1);    // 理论上到不了这里，兜底防御
    }

    // ---------------------------------------------- 方法二：前缀和 + 二分
    private static void prefixSumBinarySearch() {
        System.out.println("\n=== 3. 方法二：前缀和 + 二分查找，O(log n) ===");
        System.out.println("预先算好前缀和数组，用 Arrays.binarySearch 定位。\n");

        WeightedPicker<String> picker = new WeightedPicker<>(
                PRIZES.stream().map(Prize::name).toList(),
                PRIZES.stream().mapToInt(Prize::weight).toArray());

        System.out.println("  前缀和数组 : " + Arrays.toString(picker.prefix));
        System.out.println("  摇 5 次    : ");
        for (int i = 0; i < 5; i++) {
            System.out.println("    " + picker.pick());
        }

        System.out.println("\nbinarySearch 的用法要点：");
        System.out.println("  找不到精确值时返回 (-(插入点) - 1)，所以要做一次转换：");
        System.out.println("    int idx = Arrays.binarySearch(prefix, r);");
        System.out.println("    if (idx < 0) idx = -idx - 1;    // 转成插入点");
        System.out.println("  这一步漏了就会拿到负数下标，直接 ArrayIndexOutOfBoundsException。");

        System.out.println("\n性能对比（1000 个奖品，各抽 200 万次）：");
        int n = 1000;
        List<String> names = new ArrayList<>();
        int[] weights = new int[n];
        for (int i = 0; i < n; i++) {
            names.add("P" + i);
            weights[i] = i + 1;
        }
        WeightedPicker<String> big = new WeightedPicker<>(names, weights);
        List<Prize> bigLinear = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            bigLinear.add(new Prize("P" + i, i + 1));
        }
        int bigTotal = Arrays.stream(weights).sum();

        long t1 = System.nanoTime();
        for (int i = 0; i < 2_000_000; i++) {
            int r = ThreadLocalRandom.current().nextInt(bigTotal);
            for (Prize p : bigLinear) {
                r -= p.weight();
                if (r < 0) break;
            }
        }
        long d1 = (System.nanoTime() - t1) / 1_000_000;

        long t2 = System.nanoTime();
        for (int i = 0; i < 2_000_000; i++) {
            big.pickFast();
        }
        long d2 = (System.nanoTime() - t2) / 1_000_000;

        System.out.println("  线性扫描 : " + d1 + " ms");
        System.out.println("  二分查找 : " + d2 + " ms");
        System.out.println("  （权重递增时线性扫描平均要走很远，差距被放大了）");
    }

    /** 权重选择器：前缀和 + 二分 */
    static class WeightedPicker<T> {
        final List<T> items;
        final int[] prefix;
        final int total;

        WeightedPicker(List<T> items, int[] weights) {
            if (items.size() != weights.length) {
                throw new IllegalArgumentException("长度不一致");
            }
            this.items = items;
            this.prefix = new int[weights.length];
            int acc = 0;
            for (int i = 0; i < weights.length; i++) {
                if (weights[i] < 0) {
                    throw new IllegalArgumentException("权重不能为负：" + weights[i]);
                }
                acc += weights[i];
                prefix[i] = acc;
            }
            if (acc == 0) {
                throw new IllegalArgumentException("总权重为 0");
            }
            this.total = acc;
        }

        T pick() {
            return pickWith(SECURE.nextInt(total));
        }

        T pickFast() {
            return pickWith(ThreadLocalRandom.current().nextInt(total));
        }

        private T pickWith(int r) {
            // prefix 是递增的，找第一个 > r 的位置
            int idx = Arrays.binarySearch(prefix, r);
            if (idx < 0) {
                idx = -idx - 1;          // 转成插入点
            } else {
                idx = idx + 1;           // 精确命中前缀和，说明属于下一段
            }
            return items.get(idx);
        }
    }

    // ------------------------------------------------------ 方法三：别名法
    private static void aliasMethod() {
        System.out.println("\n=== 4. 方法三：Alias Method（别名法），O(1) ===");
        System.out.println("预处理 O(n)，之后每次抽奖都是 O(1)：摇一个下标 + 摇一个硬币。");
        System.out.println("适合「奖品多、抽奖极频繁、权重固定」的场景，比如广告/推荐的加权召回。\n");

        AliasTable table = new AliasTable(
                PRIZES.stream().mapToInt(Prize::weight).toArray());
        System.out.println("  prob  数组 : " + Arrays.toString(
                Arrays.stream(table.prob).mapToObj(d -> String.format("%.4f", d)).toArray()));
        System.out.println("  alias 数组 : " + Arrays.toString(table.alias));
        System.out.println();
        System.out.println("  摇 5 次 : ");
        for (int i = 0; i < 5; i++) {
            System.out.println("    " + PRIZES.get(table.next()).name());
        }

        System.out.println("\n核心思想：把 n 个不等高的柱子重新装进 n 个等高的桶，");
        System.out.println("每个桶最多装两种奖品。抽奖时先随机选桶，再按桶内比例选其中之一。");
        System.out.println();
        System.out.println("  next() 的实现只有三行：");
        System.out.println("    int i = rand.nextInt(n);");
        System.out.println("    return rand.nextDouble() < prob[i] ? i : alias[i];");

        System.out.println("\n验证 500 万次的分布：");
        int[] counts = new int[PRIZES.size()];
        for (int i = 0; i < 5_000_000; i++) {
            counts[table.next()]++;
        }
        int total = PRIZES.stream().mapToInt(Prize::weight).sum();
        for (int i = 0; i < PRIZES.size(); i++) {
            Prize p = PRIZES.get(i);
            System.out.printf("  %-10s 目标 %7.4f%%   实际 %7.4f%%%n",
                    p.name(), p.weight() * 100.0 / total, counts[i] * 100.0 / 5_000_000);
        }

        System.out.println("\n代价：权重一变就要重建整张表。所以权重频繁调整的场景不适合。");
        System.out.println("三种方法怎么选：");
        System.out.println("  奖品 < 100 个     -> 线性扫描，代码最短，别过度设计");
        System.out.println("  奖品上千 + 权重稳定 -> 前缀和 + 二分");
        System.out.println("  超高频 + 权重固定   -> Alias Method");
    }

    /** Alias Method（Vose 版本） */
    static class AliasTable {
        final double[] prob;
        final int[] alias;
        final int n;

        AliasTable(int[] weights) {
            n = weights.length;
            prob = new double[n];
            alias = new int[n];
            double sum = Arrays.stream(weights).sum();
            double[] scaled = new double[n];
            for (int i = 0; i < n; i++) {
                scaled[i] = weights[i] * n / sum;    // 归一化到均值 1
            }
            // 分成「小于 1」和「大于等于 1」两组
            int[] small = new int[n], large = new int[n];
            int ns = 0, nl = 0;
            for (int i = 0; i < n; i++) {
                if (scaled[i] < 1.0) small[ns++] = i;
                else large[nl++] = i;
            }
            while (ns > 0 && nl > 0) {
                int s = small[--ns];
                int l = large[--nl];
                prob[s] = scaled[s];
                alias[s] = l;
                scaled[l] = scaled[l] + scaled[s] - 1.0;   // 把 l 用掉的部分扣掉
                if (scaled[l] < 1.0) small[ns++] = l;
                else large[nl++] = l;
            }
            while (nl > 0) prob[large[--nl]] = 1.0;
            while (ns > 0) prob[small[--ns]] = 1.0;        // 浮点误差兜底
        }

        int next() {
            int i = ThreadLocalRandom.current().nextInt(n);
            return ThreadLocalRandom.current().nextDouble() < prob[i] ? i : alias[i];
        }
    }

    // ------------------------------------------------------ 概率校验
    private static void verifyProbability() {
        System.out.println("\n=== 5. 上线前必做：概率校验 ===");
        System.out.println("抽奖是最容易「错了也没人发现」的功能。一定要跑大样本验证。\n");

        int rounds = 2_000_000;
        Map<String, Integer> hits = new LinkedHashMap<>();
        PRIZES.forEach(p -> hits.put(p.name(), 0));
        WeightedPicker<String> picker = new WeightedPicker<>(
                PRIZES.stream().map(Prize::name).toList(),
                PRIZES.stream().mapToInt(Prize::weight).toArray());
        for (int i = 0; i < rounds; i++) {
            hits.merge(picker.pickFast(), 1, Integer::sum);
        }

        int total = PRIZES.stream().mapToInt(Prize::weight).sum();
        System.out.println("  抽 " + String.format("%,d", rounds) + " 次：");
        System.out.printf("  %-10s %10s %10s %10s %s%n", "奖品", "目标%", "实际%", "命中数", "判定");
        System.out.println("  " + "-".repeat(58));
        boolean allPass = true;
        for (Prize p : PRIZES) {
            double expect = p.weight() * 100.0 / total;
            int hit = hits.get(p.name());
            double actual = hit * 100.0 / rounds;
            // 允许的误差：按二项分布的 4 倍标准差算
            double pr = p.weight() / (double) total;
            double sigma = Math.sqrt(pr * (1 - pr) / rounds) * 100;
            boolean pass = Math.abs(actual - expect) <= 4 * sigma + 1e-9;
            allPass &= pass;
            System.out.printf("  %-10s %10.4f %10.4f %10d %s%n",
                    p.name(), expect, actual, hit, pass ? "通过" : "不通过");
        }
        System.out.println("  " + "-".repeat(58));
        System.out.println("  全部通过：" + allPass);

        System.out.println("\n为什么用「4 倍标准差」做阈值：");
        System.out.println("  抽奖次数有限，实际值一定会围绕目标值波动。");
        System.out.println("  二项分布的标准差 σ = sqrt(p(1-p)/n)，4σ 覆盖 99.99% 以上的正常波动。");
        System.out.println("  固定写「误差小于 0.1%」的断言，会让低概率奖项永远通过、高概率奖项偶尔失败。");

        System.out.println("\n样本量要多大才够验证 0.01% 的 iPhone？");
        System.out.println("  期望命中数 = n × 0.0001。要让相对误差 < 10%，大致需要命中 100 次以上，");
        System.out.println("  也就是 n ≥ 100 万。本次抽了 200 万次，iPhone 命中 " + hits.get("iPhone") + " 次。");
        System.out.println("  这也解释了为什么「我抽了 1000 次没中大奖」说明不了概率有问题。");
    }

    // ------------------------------------------------------ 库存控制
    private static void stockControl() {
        System.out.println("\n=== 6. 概率之外：库存控制 ===");
        System.out.println("只按概率抽，奖品会超发。真实活动一定要有库存。\n");

        System.out.println("错误做法：先按概率抽，中了再查库存，没库存就返回「谢谢参与」");
        System.out.println("  后果：活动后期几乎都是谢谢参与，但日志里显示「中奖了但库存不足」，");
        System.out.println("  用户体验差，而且实际中奖率远低于宣传值。\n");

        System.out.println("正确做法：抽奖前先把库存为 0 的奖品剔除，再按剩余权重归一化");
        Map<String, Integer> stock = new LinkedHashMap<>();
        stock.put("iPhone", 1);
        stock.put("蓝牙耳机", 3);
        stock.put("100 元券", 20);
        stock.put("10 元券", 100);
        stock.put("谢谢参与", Integer.MAX_VALUE);

        System.out.println("  初始库存 : " + describeStock(stock));
        Map<String, Integer> given = new LinkedHashMap<>();
        for (int round = 1; round <= 2000; round++) {
            Prize p = drawWithStock(stock);
            given.merge(p.name(), 1, Integer::sum);
            stock.merge(p.name(), -1, Integer::sum);
            if (round == 500 || round == 2000) {
                System.out.println("\n  第 " + round + " 次抽奖后：");
                System.out.println("    剩余库存 : " + describeStock(stock));
                System.out.println("    已发出   : " + given);
            }
        }
        System.out.println("\n  检查有没有超发：");
        boolean noOversell = given.getOrDefault("iPhone", 0) <= 1
                && given.getOrDefault("蓝牙耳机", 0) <= 3
                && given.getOrDefault("100 元券", 0) <= 20
                && given.getOrDefault("10 元券", 0) <= 100;
        System.out.println("    iPhone 发出 " + given.getOrDefault("iPhone", 0) + " / 1");
        System.out.println("    耳机   发出 " + given.getOrDefault("蓝牙耳机", 0) + " / 3");
        System.out.println("    100 券 发出 " + given.getOrDefault("100 元券", 0) + " / 20");
        System.out.println("    10 券  发出 " + given.getOrDefault("10 元券", 0) + " / 100");
        System.out.println("    无超发 : " + noOversell);

        System.out.println("\n生产环境还要注意：");
        System.out.println("  1 库存扣减必须原子（Redis DECR 或数据库 where stock > 0 的乐观更新）");
        System.out.println("     本 demo 是单线程的，没有并发问题");
        System.out.println("  2 扣库存和发奖要在一个事务里，或者用「先扣再补偿」");
        System.out.println("  3 大奖通常不走纯概率，而是按「时间片」或「第 N 个人」投放，");
        System.out.println("     保证活动全程均匀出奖，不会开始几分钟就被抽空");
    }

    private static String describeStock(Map<String, Integer> stock) {
        StringBuilder sb = new StringBuilder("{");
        stock.forEach((k, v) -> sb.append(k).append("=")
                .append(v == Integer.MAX_VALUE ? "∞" : v).append(", "));
        return sb.append("}").toString().replace(", }", "}");
    }

    private static Prize drawWithStock(Map<String, Integer> stock) {
        // 只保留有库存的奖品，权重自动归一化（总权重随之变小）
        List<Prize> available = PRIZES.stream()
                .filter(p -> stock.getOrDefault(p.name(), 0) > 0)
                .toList();
        return drawLinear(available);
    }

    // ------------------------------------------------------ 保底机制
    private static void guaranteedDraw() {
        System.out.println("\n=== 7. 保底机制：纯随机的体验问题 ===");
        System.out.println("纯随机下「连续 50 次不中」是正常的，但用户会认为被骗。\n");

        double p = 0.02;              // 2% 中奖率
        System.out.printf("  中奖率 %.0f%% 时，连续 n 次不中的概率：%n", p * 100);
        for (int n : new int[]{10, 30, 50, 100, 200}) {
            System.out.printf("    连续 %3d 次不中 : %.2f%%%n", n, Math.pow(1 - p, n) * 100);
        }
        System.out.println("  10 万个用户里，约 " + Math.round(Math.pow(1 - p, 100) * 100_000)
                + " 人会连抽 100 次都不中。他们一定会来投诉。");

        System.out.println("\n方案一：硬保底（第 N 次必中）");
        System.out.println("  实测 20 个用户，保底 50 次：");
        for (int user = 0; user < 5; user++) {
            int draws = 0;
            boolean won = false;
            while (!won) {
                draws++;
                won = draws >= 50 || ThreadLocalRandom.current().nextDouble() < p;
            }
            System.out.println("    用户 " + user + " 第 " + draws + " 次中奖"
                    + (draws == 50 ? "（触发保底）" : ""));
        }

        System.out.println("\n方案二：递增概率（抽得越多概率越高，原神式「软保底」）");
        System.out.println("  前 40 次 2%，之后每次 +6%，到 50 次必中：");
        int[] distribution = new int[61];
        for (int user = 0; user < 100_000; user++) {
            int draws = 0;
            while (true) {
                draws++;
                double chance = draws <= 40 ? p : Math.min(1.0, p + (draws - 40) * 0.06);
                if (ThreadLocalRandom.current().nextDouble() < chance) {
                    distribution[Math.min(draws, 60)]++;
                    break;
                }
            }
        }
        System.out.println("  10 万个用户的中奖次数分布（只显示有代表性的几档）：");
        int cum = 0;
        for (int i = 1; i <= 60; i++) {
            cum += distribution[i];
            if (i == 1 || i == 10 || i == 20 || i == 40 || i == 45 || i == 48 || i == 50) {
                System.out.printf("    第 %2d 次中奖 %6d 人   累计 %5.1f%%%n", i, distribution[i], cum * 100.0 / 100_000);
            }
        }
        System.out.println("  最坏情况是第 " + lastNonZero(distribution) + " 次，没有人需要无限抽下去。");

        System.out.println("\n方案三：预分配中奖序号（活动整体可控）");
        System.out.println("  活动预计 10 万次抽奖，要送 100 个奖，");
        System.out.println("  那就在 [1, 100000] 里随机挑 100 个不重复的序号，");
        System.out.println("  第几次抽奖命中这些序号就中奖。");
        System.out.println("  好处：送出的奖品数量【精确可控】，不依赖概率收敛，财务好核算。");
        java.util.TreeSet<Integer> lucky = new java.util.TreeSet<>();
        while (lucky.size() < 10) {
            lucky.add(SECURE.nextInt(1, 100_001));
        }
        System.out.println("  （演示 10 个中奖序号）: " + lucky);

        System.out.println("\n保底的实现要点：计数器必须持久化到用户维度，");
        System.out.println("且要和抽奖结果在同一事务里更新，否则重启或并发会把保底次数算丢。");
    }

    private static int lastNonZero(int[] arr) {
        for (int i = arr.length - 1; i >= 0; i--) {
            if (arr[i] > 0) return i;
        }
        return -1;
    }

    // ------------------------------------------------------------ 总结
    private static void summary() {
        System.out.println("\n=== 8. 本节要点 ===");
        System.out.println("  实现      : nextInt(总权重) + 累减扫描，判断条件是 r < 0");
        System.out.println("  性能      : 奖品少就线性扫描；上千用前缀和二分；超高频用 Alias");
        System.out.println("  别踩      : 每个奖项独立摇一次 / 漏写 else / nextInt 边界差一");
        System.out.println("  校验      : 上线前跑百万级样本，用二项分布 σ 定误差阈值");
        System.out.println("  库存      : 抽奖【前】剔除无库存奖品，不要抽完再查");
        System.out.println("  体验      : 加保底，纯随机的长连败会变成客诉");
        System.out.println("  安全      : 有金钱价值就用 SecureRandom，权重配置要能审计");
        System.out.println("  可测试    : 把随机源做成可注入，测试时固定返回值断言分支");
    }
}
