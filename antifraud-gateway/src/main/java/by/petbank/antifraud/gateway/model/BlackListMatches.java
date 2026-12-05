package by.petbank.antifraud.gateway.model;

import java.util.ArrayList;
import java.util.List;

public record BlackListMatches(
        boolean ipBanned,
        boolean deviceBanned,
        List<String> matchedApps
) {

    public boolean hasAnyBlackListMatch() {
        return ipBanned || deviceBanned || (matchedApps != null && !matchedApps.isEmpty());
    }

    public String describeBlackListMatches(String ip, String deviceId) {
        List<String> triggers = new ArrayList<>(3);
        if (ipBanned) triggers.add("IP=" + ip);
        if (deviceBanned) triggers.add("Device=" + deviceId);
        if (matchedApps != null && !matchedApps.isEmpty()) triggers.add("Apps=" + matchedApps);
        return String.join(", ", triggers);
    }
}
