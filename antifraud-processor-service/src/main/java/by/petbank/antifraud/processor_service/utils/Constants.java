package by.petbank.antifraud.processor_service.utils;


public final class Constants {

    private Constants() {
        throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
    }

    public static final class RedisKey {
        public static final String REDIS_KEY_IPS = "af:blacklist:ips";
        public static final String REDIS_KEY_APPS = "af:blacklist:apps";
        public static final String REDIS_KEY_FPS = "af:blacklist:fps";
    }
}
