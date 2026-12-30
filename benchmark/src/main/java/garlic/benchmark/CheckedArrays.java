package garlic.benchmark;

import java.util.Objects;

/**
 * arrays.grlc と同じ処理を、64 ビットの整数、オーバーフロー検査、添字の検査の方法をそろえて書いた Java
 * (docs/PLAN.md の性能方針の比較 (a))
 */
final class CheckedArrays {
    static long sumElements(long[] a) {
        long sum = 0;
        for (long x : a) sum = Math.addExact(sum, x);
        return sum;
    }

    static long sumIndices(long[] a) {
        long sum = 0;
        for (long i = 0; i < a.length; i++) sum = Math.addExact(sum, a[index(i, a.length)]);
        return sum;
    }

    static long countPrimes(long n) {
        boolean[] composite = new boolean[Math.toIntExact(Math.addExact(n, 1))];
        long count = 0;
        for (long i = 2; i <= n; i++) {
            if (!composite[index(i, composite.length)]) {
                count = Math.addExact(count, 1);
                long j = Math.multiplyExact(i, i);
                while (j <= n) {
                    composite[index(j, composite.length)] = true;
                    j = Math.addExact(j, i);
                }
            }
        }
        return count;
    }

    static void insertionSort(long[] a) {
        for (long i = 1; i < a.length; i++) {
            long x = a[index(i, a.length)];
            long j = Math.subtractExact(i, 1);
            while (j >= 0 && a[index(j, a.length)] > x) {
                a[index(Math.addExact(j, 1), a.length)] = a[index(j, a.length)];
                j = Math.subtractExact(j, 1);
            }
            a[index(Math.addExact(j, 1), a.length)] = x;
        }
    }

    /** {@code Math.toIntExact} ではなく、Garlic の出力と同じ、{@code long} の {@code checkIndex} を使う。JIT の最適化の効き方が違うため */
    private static int index(long i, long length) {
        return (int) Objects.checkIndex(i, length);
    }
}
