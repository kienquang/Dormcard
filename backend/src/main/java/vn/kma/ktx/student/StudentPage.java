package vn.kma.ktx.student;

import java.util.List;

public record StudentPage(List<Student> items, long total) {
}
