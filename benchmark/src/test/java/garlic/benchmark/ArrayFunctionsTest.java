package garlic.benchmark;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 計測する 3 通りの関数が、どれも正しい答えを返すことを確かめる */
class ArrayFunctionsTest {
    @Test
    void sums() throws Throwable {
        int[] ints = {5, -3, 0, 12, 7};
        long[] longs = {5, -3, 0, 12, 7};
        assertEquals(21, GarlicArrays.sumElements(longs));
        assertEquals(21, CheckedArrays.sumElements(longs));
        assertEquals(21, PlainArrays.sumElements(ints));
        assertEquals(21, GarlicArrays.sumIndices(longs));
        assertEquals(21, CheckedArrays.sumIndices(longs));
        assertEquals(21, PlainArrays.sumIndices(ints));
    }

    @Test
    void countsPrimes() throws Throwable {
        int[][] expected = {{1, 0}, {2, 1}, {10, 4}, {25, 9}, {100_000, 9592}};
        for (int[] pair : expected) {
            assertEquals(pair[1], GarlicArrays.countPrimes(pair[0]));
            assertEquals(pair[1], CheckedArrays.countPrimes(pair[0]));
            assertEquals(pair[1], PlainArrays.countPrimes(pair[0]));
        }
    }

    @Test
    void sorts() throws Throwable {
        long[] sorted = {-3, 0, 5, 5, 7, 12};
        long[] garlic = {5, -3, 12, 0, 7, 5};
        long[] checked = garlic.clone();
        int[] plain = {5, -3, 12, 0, 7, 5};
        GarlicArrays.insertionSort(garlic);
        CheckedArrays.insertionSort(checked);
        PlainArrays.insertionSort(plain);
        assertArrayEquals(sorted, garlic);
        assertArrayEquals(sorted, checked);
        assertArrayEquals(new int[] {-3, 0, 5, 5, 7, 12}, plain);
    }

    /** 合計のあふれの検査が、Garlic と、条件をそろえた Java の両方にあること。ほかの関数は、普通の入力ではあふれない */
    @Test
    void detectsOverflow() {
        long[] a = {Long.MAX_VALUE, 1};
        assertThrows(ArithmeticException.class, () -> GarlicArrays.sumElements(a));
        assertThrows(ArithmeticException.class, () -> CheckedArrays.sumElements(a));
        assertThrows(ArithmeticException.class, () -> GarlicArrays.sumIndices(a));
        assertThrows(ArithmeticException.class, () -> CheckedArrays.sumIndices(a));
    }
}
