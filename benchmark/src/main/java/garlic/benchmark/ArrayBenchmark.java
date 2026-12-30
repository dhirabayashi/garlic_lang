package garlic.benchmark;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.TimeUnit;

/** 名前の末尾は、Garlic、条件をそろえた Java({@link CheckedArrays})、普通の Java({@link PlainArrays})の区別 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
// どの処理も 1 ミリ秒未満なので、短い反復でも数百回は呼ばれる。差が出やすい JVM の起動は 3 回にする。
// countPrimes は、ウォームアップが 1 秒では足りなかった
@Warmup(iterations = 10, time = 200, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 5, time = 200, timeUnit = TimeUnit.MILLISECONDS)
@Fork(3)
public class ArrayBenchmark {
    // final にしない。定数として畳み込まれるのを防ぐため
    private int[] ints = new Random(1).ints(10_000, 0, 1_000_000).toArray();
    private long[] longs = Arrays.stream(ints).asLongStream().toArray();
    private int limit = 100_000;

    private int[] unsortedInts = Arrays.copyOf(ints, 1_000);
    private long[] unsortedLongs = Arrays.copyOf(longs, 1_000);

    @Benchmark
    public long sumElementsGarlic() throws Throwable {
        return GarlicArrays.sumElements(longs);
    }

    @Benchmark
    public long sumElementsChecked() {
        return CheckedArrays.sumElements(longs);
    }

    @Benchmark
    public long sumElementsPlain() {
        return PlainArrays.sumElements(ints);
    }

    @Benchmark
    public long sumIndicesGarlic() throws Throwable {
        return GarlicArrays.sumIndices(longs);
    }

    @Benchmark
    public long sumIndicesChecked() {
        return CheckedArrays.sumIndices(longs);
    }

    @Benchmark
    public long sumIndicesPlain() {
        return PlainArrays.sumIndices(ints);
    }

    @Benchmark
    public long countPrimesGarlic() throws Throwable {
        return GarlicArrays.countPrimes(limit);
    }

    @Benchmark
    public long countPrimesChecked() {
        return CheckedArrays.countPrimes(limit);
    }

    @Benchmark
    public int countPrimesPlain() {
        return PlainArrays.countPrimes(limit);
    }

    // ソートは配列を書き換えるので、毎回複製する。複製の時間はソートに比べてごく短く、どれにも同じように入る

    @Benchmark
    public long[] insertionSortGarlic() throws Throwable {
        long[] a = unsortedLongs.clone();
        GarlicArrays.insertionSort(a);
        return a;
    }

    @Benchmark
    public long[] insertionSortChecked() {
        long[] a = unsortedLongs.clone();
        CheckedArrays.insertionSort(a);
        return a;
    }

    @Benchmark
    public int[] insertionSortPlain() {
        int[] a = unsortedInts.clone();
        PlainArrays.insertionSort(a);
        return a;
    }
}
