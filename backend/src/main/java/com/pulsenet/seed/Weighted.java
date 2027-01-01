package com.pulsenet.seed;

import java.util.Arrays;
import java.util.Random;
import java.util.function.IntToDoubleFunction;

/** Draws indexes with given weights by binary search over the cumulative distribution. */
final class Weighted {

  private final double[] cumulative;

  Weighted(int size, IntToDoubleFunction weight) {
    cumulative = new double[size];
    double sum = 0;
    for (int i = 0; i < size; i++) {
      sum += weight.applyAsDouble(i);
      cumulative[i] = sum;
    }
  }

  int draw(Random random) {
    double target = random.nextDouble() * cumulative[cumulative.length - 1];
    int index = Arrays.binarySearch(cumulative, target);
    return Math.min(index >= 0 ? index : -index - 1, cumulative.length - 1);
  }
}
