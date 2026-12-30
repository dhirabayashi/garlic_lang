package garlic.benchmark;

/** arrays.grlc と同じ処理を、普通に書いた Java(docs/PLAN.md の性能方針の比較 (b))。整数は、合計のほかは {@code int} */
final class PlainArrays {
    static long sumElements(int[] a) {
        long sum = 0;
        for (int x : a) sum += x;
        return sum;
    }

    static long sumIndices(int[] a) {
        long sum = 0;
        for (int i = 0; i < a.length; i++) sum += a[i];
        return sum;
    }

    static int countPrimes(int n) {
        boolean[] composite = new boolean[n + 1];
        int count = 0;
        for (int i = 2; i <= n; i++) {
            if (!composite[i]) {
                count++;
                // i * i は int であふれることがある
                for (long j = (long) i * i; j <= n; j += i) composite[(int) j] = true;
            }
        }
        return count;
    }

    static void insertionSort(int[] a) {
        for (int i = 1; i < a.length; i++) {
            int x = a[i];
            int j = i - 1;
            while (j >= 0 && a[j] > x) {
                a[j + 1] = a[j];
                j--;
            }
            a[j + 1] = x;
        }
    }
}
