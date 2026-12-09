package com.somtop.common.api;

import java.util.List;

public record PageResult<T>(List<T> rows, long total, int page, int pageSize) {
}
