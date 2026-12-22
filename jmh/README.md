# jmh module
Module for performance-testing using the [JMH](https://openjdk.java.net/projects/code-tools/jmh/) framework.

See [PERFORMANCE.md](PERFORMANCE.md) for 5.0 against 4.2, and [EXPERIMENTS.md](EXPERIMENTS.md) for optimizations which
were measured and did not help.

## Introduction
Performance analysis is complicated due to the dynamic nature of the JVM Hotspot implementation. 

For example the JVM Hotspot is affected by the classes it loads and better optimize when there is only one implementation of an interface in use. 

In practice much of the dynamic nature can be handled by using so-called forks and warmups:

 * forks makes sure the individual benchmarks run alone
 * warmups makes sure optimizations by the JVM Hotspot are finished before the measurements are taken

## Getting started
Get familiar with JMH:

 * [baeldung](https://www.baeldung.com/java-microbenchmark-harness)
 * [jenkov](http://tutorials.jenkov.com/java-performance/jmh.html)
 
Download a profiler like [VisualVM](https://visualvm.github.io/) for drilling down to method level during development.

In this project, there are end-to-end benchmarks which touch the most commonly used code paths: `EgyPackagerBenchmark` (small orders), `TychoBenchmark` and `BouwkampCodeBruteForcePackagerBenchmark`.

Execute `EgyPackagerBenchmark` using the command

```
mvn clean package && java -jar jmh/target/benchmark.jar EgyPackagerBenchmark -rf json
```

and view the resulting `jmh-result.json` by dropping the file into a [visualizer](https://jmh.morethan.io).

Remember to disable CPU turbo / boost in BIOS, and close active programs competing for CPU resources.

### Tight brute force

One operation of `TightBruteForceBenchmark` packs 20 orders starting at `firstSeed` (default 1000), each with two container
sizes. Use the same seeds for both builds. A single difficult order can dominate a batch, so compare several batches.

```sh
./mvnw -B -ntp -Pdev -pl jmh -am -DskipTests clean package
java -jar jmh/target/benchmark.jar 'TightBruteForceBenchmark\.(packager|fastPackager)$' \
  -p boxes=8 -p firstSeed=1000,2000,2020,2040,2060,2080 -t 1 -f 1 -wf 0 -wi 3 -w 1s -i 5 -r 1s -prof gc -foe true -rf json
```

For the loop's exact tie-breaking, add `-jvmArgsAppend "-Dtree.anyBest=false"`. A timeout fails the measurement.

### False sharing
Some resources might be subject to so-called [false sharing](https://www.baeldung.com/java-false-sharing-contended). Run test using the `perf` tools, for example using the command

```
mvn clean install && perf stat -d  java -jar jmh/target/benchmark.jar ParallelIteratorBenchmark -rf json
```

### Performance analysis
Analyze the source code, tweak the end-to-end and noop benchmarks and/or use a profiler to identify hotspots. 

Benchmarks can be executed as standalone programs (using `main(..)` method) directly from your IDE. This is less accurate than running from the command line, but convenient during active development, especially for drilling down using a profiler like [VisualVM](https://visualvm.github.io/) or such. 

## Writing a benchmark
Once a potential hotspot is identified, capture the initial state by writing a baseline benchmark. If missing, add unit tests, so you're sure to be comparing apples to apples. Also add a (as close as possible) no-operation / pass-through benchmark to sanity-check the upper limit on your results. Please note that this will need to be submitted in its own PR.

Then add alternative implementations and their corresponding benchmarks. The benchmarks you want to compare go into the same class file (so that the visualizer presents them together).
