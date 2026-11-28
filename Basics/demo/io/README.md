# 文件读取配套代码

对应文档：[Java 基础之文件读取](../Java基础之文件读取.md)

## 基础示例

```bash
cd Basics/demo/io
javac -encoding UTF-8 -d build $(find s01_stream s02_charset s03_modern s04_perf s05_pitfalls s06_case -name '*.java')
cd build
java -Dfile.encoding=UTF-8 ByteStreamDemo
```

数据文件在 `build/data/` 下自动生成，可随时删除。

## 实战场景（单文件运行）

```bash
cd Basics/demo/io/s07_real
java -Dfile.encoding=UTF-8 LogReport.java
java -Dfile.encoding=UTF-8 CsvImport.java
java -cp resources -Dfile.encoding=UTF-8 ConfigDemo.java   # 默认配置在 resources/ 里
```

数据文件在 `s07_real/data/` 下自动生成。

| 目录 | 程序 | 说明 |
|---|---|---|
| `s01_stream` | `ByteStreamDemo` | `read()` / `read(byte[])` 的返回值 |
| | `CopyCompare` | 四种拷贝写法，缓冲与非缓冲的差距 |
| `s02_charset` | `CharsetDemo` | UTF-8 与 GBK 互读、非法字节 |
| | `BomDemo` | UTF-8 BOM 导致首行 `equals` 失败 |
| | `LineEndingDemo` | `\n` / `\r\n` / `\r` 与 `readLine` |
| `s03_modern` | `ModernReadDemo` | `Files.readString` / `readAllLines` / `lines` |
| | `ScannerVsBuffered` | 20 万行逐行读的性能对比 |
| `s04_perf` | `ReadPerf` | 同一文件七种读法横评（单次运行） |
| `s05_pitfalls` | `ReadReturnDemo` | `available()`、EOF 判断 |
| | `ResourceDemo` | try-with-resources 关闭顺序与异常抑制 |
| | `RandomAccessDemo` | 定位读写 |
| | `PathAndClasspathDemo` | 相对路径、中文路径、classpath |
| `s06_case` | `LogAnalyzer` | 流式统计日志级别与 Top N 错误 |
| `s07_real` | `ConfigDemo` | classpath 默认配置 + 外部覆盖 + 必填校验 |
| | `LogReport` | 5 万行日志单遍统计，内存与文件大小无关 |
| | `CsvImport` | GBK CSV 清洗成 UTF-8，脏行带行号跳过 |
