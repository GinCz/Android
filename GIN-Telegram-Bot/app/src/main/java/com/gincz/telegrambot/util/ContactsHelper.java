package com.gincz.telegrambot.util;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.provider.ContactsContract;

/**
 * Read-only contact lookup for authorized Telegram queries.
 */
public class ContactsHelper {

    /** Returns up to {@code limit} "Name — +7..." lines, optionally filtered by {@code query}. */
    public static String buildList(Context context, String query, int limit) {
        StringBuilder sb = new StringBuilder();
        Cursor cursor = null;
        try {
            ContentResolver cr = context.getContentResolver();
            String[] projection = new String[]{
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
            };
            String selection = null;
            String[] args = null;
            if (query != null && !query.trim().isEmpty()) {
                selection = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?";
                args = new String[]{"%" + query.trim() + "%"};
            }

            cursor = cr.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection, selection, args,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
            );

            if (cursor == null || cursor.getCount() == 0) {
                return "Контакты не найдены.";
            }

            int count = 0;
            String lastName = null;
            while (cursor.moveToNext() && count < limit) {
                String name = cursor.getString(0);
                String number = cursor.getString(1);
                if (name == null || name.trim().isEmpty()) name = "Без имени";
                if (number == null) number = "";
                // Skip duplicate entries of the same person/number pair.
                String line = name.trim() + " | " + number.trim();
                if (line.equals(lastName)) continue;
                lastName = line;

                sb.append("• <b>").append(escape(name.trim())).append("</b> — <code>")
                        .append(escape(number.trim())).append("</code>\n");
                count++;
            }
            if (count == 0) return "Контакты не найдены.";
        } catch (SecurityException se) {
            return "⛔ Нет разрешения на чтение контактов (READ_CONTACTS).";
        } catch (Exception e) {
            return "⚠️ Ошибка чтения контактов: " + escape(String.valueOf(e.getMessage()));
        } finally {
            if (cursor != null) {
                try { cursor.close(); } catch (Exception ignored) {}
            }
        }
        return sb.toString().trim();
    }

    public static int count(Context context) {
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(
                    ContactsContract.Contacts.CONTENT_URI,
                    new String[]{ContactsContract.Contacts._ID},
                    null, null, null);
            return cursor != null ? cursor.getCount() : 0;
        } catch (Exception e) {
            return -1;
        } finally {
            if (cursor != null) {
                try { cursor.close(); } catch (Exception ignored) {}
            }
        }
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
