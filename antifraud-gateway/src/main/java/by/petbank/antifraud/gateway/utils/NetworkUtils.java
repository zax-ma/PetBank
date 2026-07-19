package by.petbank.antifraud.gateway.utils;

import jakarta.servlet.http.HttpServletRequest;

public final class NetworkUtils {

    public NetworkUtils() {
        throw new UnsupportedOperationException("Утилитный класс");
    }

    public static String getRealIp(HttpServletRequest request){
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if(xForwardedFor != null && !xForwardedFor.isEmpty()){
            String[] ips = xForwardedFor.split(",");
            return ips[0].trim();
        }
        return request.getRemoteAddr();
    }
}
