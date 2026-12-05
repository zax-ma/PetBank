package by.petbank.antifraud.gateway.utils;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.ui.freemarker.FreeMarkerTemplateUtils;

public final class NetworkUtils {

    private NetworkUtils() {
        throw new UnsupportedOperationException("Утилитный класс");
    }

    public static String getRealIp(HttpServletRequest request){
        if (request == null){
            return "0.0.0.0";
        }

        String xRealIp = request.getHeader("X-Real-IP");
        if (isValidIp(xRealIp)) {
            return xRealIp.trim();
        }

        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isBlank()) {
            int lastComma = xForwardedFor.lastIndexOf(',');
            String candidate = (lastComma == -1)
                    ? xForwardedFor.trim()
                    : xForwardedFor.substring(lastComma + 1).trim();

            if (isValidIp(candidate)) {
                return candidate;
            }
        }

        return request.getRemoteAddr();
    }

    private static boolean isValidIp(String ip){
        return ip != null
                && !ip.isBlank()
                && !"unknown".equalsIgnoreCase(ip.trim())
                && ip.length() <= 45;
    }
}
