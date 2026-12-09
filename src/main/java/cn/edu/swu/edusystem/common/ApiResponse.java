package cn.edu.swu.edusystem.common;

public record ApiResponse<T>(Object code, String message, T data) {
    public static <T> ApiResponse<T> ok(T data) { return new ApiResponse<>(0, "success", data); }
    public static ApiResponse<Void> error(String code, String message) { return new ApiResponse<>(code, message, null); }
}
