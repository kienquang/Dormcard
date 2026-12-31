package vn.kma.ktx.student;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/students")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
class StudentController {
    private final StudentService students;

    StudentController(StudentService students) {
        this.students = students;
    }

    @GetMapping
    StudentPage list(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "false") boolean unhoused,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return unhoused ? students.searchUnhoused(q, page, size) : students.search(q, page, size);
    }

    @GetMapping("/{id}")
    Student get(@PathVariable long id) {
        return students.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Student create(@AuthenticationPrincipal Jwt token, @Valid @RequestBody StudentInput input) {
        return students.create(token.getSubject(), input);
    }

    @PutMapping("/{id}")
    Student update(@AuthenticationPrincipal Jwt token, @PathVariable long id,
            @Valid @RequestBody StudentInput input) {
        return students.update(token.getSubject(), id, input);
    }
}
