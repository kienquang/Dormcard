package vn.kma.ktx.web;

import java.util.List;

/** Mot trang ket qua: {items, total}. */
public record PageResult<T>(List<T> items, long total) {
    public static final int MAX_SIZE = 100;
}
