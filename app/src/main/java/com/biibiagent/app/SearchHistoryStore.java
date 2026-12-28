package com.biibiagent.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;

/** Persistent local search history shown in the search landing drawer. */
final class SearchHistoryStore {
    private static final String PREFS = "biibiagent_search_history";
    private static final String KEY = "items";
    private static final int LIMIT = 20;

    private SearchHistoryStore() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, 0);
    }

    static List<String> load(Context context) {
        ArrayList<String> out = new ArrayList();
        String raw = prefs(context).getString(KEY, "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length() && out.size() < LIMIT; i += 1) {
                String value = array.optString(i, "").trim();
                if (!value.isEmpty() && !out.contains(value)) out.add(value);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    static List<String> add(Context context, String keyword) {
        String term = keyword == null ? "" : keyword.trim();
        List<String> items = load(context);
        if (term.isEmpty()) return items;
        items.remove(term);
        items.add(0, term);
        while (items.size() > LIMIT) items.remove(items.size() - 1);
        save(context, items);
        return items;
    }

    static List<String> remove(Context context, String keyword) {
        List<String> items = load(context);
        items.remove(keyword);
        save(context, items);
        return items;
    }

    static void clear(Context context) {
        save(context, new ArrayList());
    }

    private static void save(Context context, List<String> items) {
        JSONArray array = new JSONArray();
        for (String item : items) array.put(item);
        prefs(context).edit().putString(KEY, array.toString()).apply();
    }
}
