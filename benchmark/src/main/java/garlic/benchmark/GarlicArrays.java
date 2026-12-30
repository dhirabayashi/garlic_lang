package garlic.benchmark;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * arrays.grlc の関数を呼ぶ。Garlic はまだパッケージに対応しておらず、名前のないパッケージのクラスは、
 * 名前のあるパッケージの Java のソースから参照できないので、メソッドハンドルを使う。{@code static final} なので、JIT は直接の呼び出しと同じように展開できる。
 */
final class GarlicArrays {
    private static final MethodHandle SUM_ELEMENTS = find("sumElements", long.class, long[].class);
    private static final MethodHandle SUM_INDICES = find("sumIndices", long.class, long[].class);
    private static final MethodHandle COUNT_PRIMES = find("countPrimes", long.class, long.class);
    private static final MethodHandle INSERTION_SORT = find("insertionSort", void.class, long[].class);

    static long sumElements(long[] a) throws Throwable {
        return (long) SUM_ELEMENTS.invokeExact(a);
    }

    static long sumIndices(long[] a) throws Throwable {
        return (long) SUM_INDICES.invokeExact(a);
    }

    static long countPrimes(long n) throws Throwable {
        return (long) COUNT_PRIMES.invokeExact(n);
    }

    static void insertionSort(long[] a) throws Throwable {
        INSERTION_SORT.invokeExact(a);
    }

    private static MethodHandle find(String name, Class<?> result, Class<?> parameter) {
        try {
            return MethodHandles.lookup().findStatic(Class.forName("ArraysGarlic"), name, MethodType.methodType(result, parameter));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }
}
