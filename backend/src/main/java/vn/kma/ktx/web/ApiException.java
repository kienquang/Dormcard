package vn.kma.ktx.web;

import org.springframework.http.HttpStatus;

/** Loi tra ve cho client; code on dinh de giao dien dich, message chi de tham khao. */
public class ApiException extends RuntimeException {
    private final transient HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
