package com.gincz.telegrambot.data;

import android.content.Context;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

public class AccessManager {
    private static final String TAG = "GIN-AccessManager";
    private static AccessManager instance;
    private final Context context;
    private final ConfigManager config;
    private final SecureRandom random = new SecureRandom();

    public static class AuthorizedUser {
        public long userId;
        public String username;
        public String fullName;
        public boolean canControlMedia = true;
        public boolean canViewStatus = true;
        public boolean isAdmin = false;
        public long addedTimestamp;

        public AuthorizedUser() {}

        public AuthorizedUser(long userId, String username, String fullName, boolean canControlMedia, boolean canViewStatus, boolean isAdmin) {
            this.userId = userId;
            this.username = username != null ? username : "";
            this.fullName = fullName != null ? fullName : "";
            this.canControlMedia = canControlMedia;
            this.canViewStatus = canViewStatus;
            this.isAdmin = isAdmin;
            this.addedTimestamp = System.currentTimeMillis();
        }

        public JSONObject toJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("userId", userId);
                obj.put("username", username);
                obj.put("fullName", fullName);
                obj.put("canControlMedia", canControlMedia);
                obj.put("canViewStatus", canViewStatus);
                obj.put("isAdmin", isAdmin);
                obj.put("addedTimestamp", addedTimestamp);
            } catch (Exception ignored) {}
            return obj;
        }

        public static AuthorizedUser fromJson(JSONObject obj) {
            AuthorizedUser user = new AuthorizedUser();
            if (obj == null) return user;
            user.userId = obj.optLong("userId", 0L);
            user.username = obj.optString("username", "");
            user.fullName = obj.optString("fullName", "");
            user.canControlMedia = obj.optBoolean("canControlMedia", true);
            user.canViewStatus = obj.optBoolean("canViewStatus", true);
            user.isAdmin = obj.optBoolean("isAdmin", false);
            user.addedTimestamp = obj.optLong("addedTimestamp", System.currentTimeMillis());
            return user;
        }
    }

    private AccessManager(Context context) {
        this.context = context.getApplicationContext();
        this.config = ConfigManager.getInstance(this.context);
    }

    public static synchronized AccessManager getInstance(Context context) {
        if (instance == null) {
            instance = new AccessManager(context);
        }
        return instance;
    }

    public boolean isPrimaryAdmin(long userId) {
        String primaryChat = config.getChatId();
        if (primaryChat == null || primaryChat.isEmpty()) return false;
        try {
            return Long.parseLong(primaryChat) == userId;
        } catch (Exception e) {
            return primaryChat.equals(String.valueOf(userId));
        }
    }

    public boolean isAuthorized(long userId) {
        if (isPrimaryAdmin(userId)) return true;
        List<AuthorizedUser> users = getAuthorizedUsers();
        for (AuthorizedUser u : users) {
            if (u.userId == userId) return true;
        }
        return false;
    }

    public boolean canControlMedia(long userId) {
        if (isPrimaryAdmin(userId)) return true;
        AuthorizedUser user = getUser(userId);
        return user != null && user.canControlMedia;
    }

    public boolean canViewStatus(long userId) {
        if (isPrimaryAdmin(userId)) return true;
        AuthorizedUser user = getUser(userId);
        return user != null && user.canViewStatus;
    }

    public AuthorizedUser getUser(long userId) {
        List<AuthorizedUser> users = getAuthorizedUsers();
        for (AuthorizedUser u : users) {
            if (u.userId == userId) return u;
        }
        return null;
    }

    public synchronized List<AuthorizedUser> getAuthorizedUsers() {
        List<AuthorizedUser> list = new ArrayList<>();
        String jsonStr = config.getAuthorizedUsersJson();
        if (jsonStr == null || jsonStr.trim().isEmpty()) return list;

        try {
            JSONArray arr = new JSONArray(jsonStr);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                list.add(AuthorizedUser.fromJson(obj));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error parsing authorized users JSON: " + e.getMessage());
        }
        return list;
    }

    public synchronized void saveAuthorizedUsers(List<AuthorizedUser> users) {
        JSONArray arr = new JSONArray();
        for (AuthorizedUser u : users) {
            arr.put(u.toJson());
        }
        config.setAuthorizedUsersJson(arr.toString());
    }

    public synchronized void addUser(AuthorizedUser user) {
        if (user == null || user.userId == 0) return;
        List<AuthorizedUser> users = getAuthorizedUsers();
        // Remove existing if present to update
        for (int i = users.size() - 1; i >= 0; i--) {
            if (users.get(i).userId == user.userId) {
                users.remove(i);
            }
        }
        users.add(user);
        saveAuthorizedUsers(users);
        Log.i(TAG, "Added authorized user: " + user.userId + " (" + user.username + ")");
    }

    public synchronized boolean removeUser(long userId) {
        List<AuthorizedUser> users = getAuthorizedUsers();
        boolean removed = false;
        for (int i = users.size() - 1; i >= 0; i--) {
            if (users.get(i).userId == userId) {
                users.remove(i);
                removed = true;
            }
        }
        if (removed) {
            saveAuthorizedUsers(users);
            Log.i(TAG, "Removed authorized user: " + userId);
        }
        return removed;
    }

    public synchronized String generatePairingCode() {
        int num = 1000 + random.nextInt(9000);
        String code = String.valueOf(num);
        long expiry = System.currentTimeMillis() + (15 * 60 * 1000); // 15 minutes TTL
        config.setPairingCode(code, expiry);
        return code;
    }

    public synchronized String getActivePairingCode() {
        long expiry = config.getPairingExpiry();
        String code = config.getPairingCode();
        if (code != null && !code.isEmpty() && System.currentTimeMillis() < expiry) {
            return code;
        }
        return generatePairingCode();
    }

    public synchronized boolean verifyPairingCode(String inputCode) {
        if (inputCode == null || inputCode.trim().isEmpty()) return false;
        long expiry = config.getPairingExpiry();
        String currentCode = config.getPairingCode();
        if (System.currentTimeMillis() > expiry) return false;
        return inputCode.trim().equals(currentCode);
    }

    public synchronized boolean authorizeNewUser(long userId, String username, String fullName, String code) {
        if (!config.isPairingAllowed()) {
            Log.w(TAG, "Pairing denied: isPairingAllowed is false");
            return false;
        }
        if (!verifyPairingCode(code)) {
            Log.w(TAG, "Pairing failed: invalid code " + code);
            return false;
        }

        AuthorizedUser user = new AuthorizedUser(userId, username, fullName, true, true, false);
        addUser(user);
        // Refresh pairing code after successful pairing
        generatePairingCode();
        return true;
    }
}
