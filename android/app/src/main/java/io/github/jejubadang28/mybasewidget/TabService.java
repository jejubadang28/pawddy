package io.github.jejubadang28.mybasewidget;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** 안드로이드 11 이하에서 새 위젯의 메모·일정 목록을 채워요(12 이상은 TabWidget 이 바로 넣어요). */
public class TabService extends RemoteViewsService {
    static final String EXTRA_KIND = "kind";

    @Override
    public RemoteViewsFactory onGetViewFactory(Intent in) {
        return new Factory(getApplicationContext(), in.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0), in.getStringExtra(EXTRA_KIND));
    }

    private static final class Factory implements RemoteViewsFactory {
        private final Context c;
        private final int id;
        private final boolean memo;
        private final List<RemoteViews> rows = new ArrayList<>();
        private final List<Long> keys = new ArrayList<>();

        Factory(Context c, int id, String kind) {
            this.c = c;
            this.id = id;
            this.memo = !"day".equals(kind);
        }

        @Override
        public void onCreate() {
        }

        @Override
        public void onDataSetChanged() {
            rows.clear();
            keys.clear();
            JSONObject store = Data.parse(Data.prefs(c).getString("store", "{}"));
            if (memo) {
                TabWidget.Colors col = new TabWidget.Colors(c);
                JSONArray all = Data.todos(store);
                for (int i = 0; i < all.length(); i++) {
                    JSONObject t = all.optJSONObject(i);
                    rows.add(TabWidget.memoRow(c, col, id, t));
                    keys.add(t.optLong("at") != 0 ? t.optLong("at") : -1 - i);
                }
            } else {
                List<RemoteViews> list = TabWidget.dayRows(c, new TabWidget.Colors(c), store, TabWidget.selected(Data.prefs(c), id), LocalDate.now(), null);
                for (int i = 0; i < list.size(); i++) {
                    rows.add(list.get(i));
                    keys.add((long) i);
                }
            }
        }

        @Override
        public void onDestroy() {
            rows.clear();
        }

        @Override
        public int getCount() {
            return rows.size();
        }

        @Override
        public RemoteViews getViewAt(int pos) {
            return pos < rows.size() ? rows.get(pos) : null;
        }

        @Override
        public RemoteViews getLoadingView() {
            return null;
        }

        @Override
        public int getViewTypeCount() {
            return 1;
        }

        @Override
        public long getItemId(int pos) {
            return pos < keys.size() ? keys.get(pos) : pos;
        }

        @Override
        public boolean hasStableIds() {
            return memo;
        }
    }
}
