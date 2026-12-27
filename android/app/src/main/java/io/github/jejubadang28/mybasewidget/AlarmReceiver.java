package io.github.jejubadang28.mybasewidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * 예약한 알람이 오면 울릴지 정해요(일어났으면·이미 했으면 건너뛰기) → 울리는 서비스를 켜고 이 칸을 다음 날로 다시 예약해요.
 * 시각마다 따로 예약돼 있어서, 한 번을 건너뛰거나 못 울려도 다른 시각은 그대로 울려요.
 * 폰을 다시 켰거나 시간·시간대가 바뀌면 다시 예약해요.
 */
public class AlarmReceiver extends BroadcastReceiver {
    static final String ACTION_FIRE = "io.github.jejubadang28.mybasewidget.ALARM_FIRE";

    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent == null ? null : intent.getAction();
        if (!ACTION_FIRE.equals(a)) {
            Alarms.schedule(c);
            Render.updateAll(c);
            return;
        }
        int id = intent.getIntExtra("id", 0), min = intent.getIntExtra("min", 0);
        String mode = intent.getStringExtra("mode");
        if (mode == null) mode = "ring";
        Alarms.fired(c, intent.getIntExtra("code", 0), intent.getLongExtra("at", 0));
        if (!"ring".equals(mode)) Alarms.clearPending(c, id);   // 다시 울림·깨어 있어요? 는 한 번 쓰면 끝
        Alarms.Alarm al = Alarms.get(c, id);
        boolean ring = al != null && (al.on || !"ring".equals(mode));
        if (ring && "ring".equals(mode) && !Alarms.isTest(mode)) {
            // 알람을 고쳐서 이 시각을 뺐으면 울리지 않아요
            boolean has = false;
            for (int m : al.times) if (m == min) has = true;
            if (!has) ring = false;
        }
        if (ring && "ring".equals(mode) && AlarmService.ringingId == id && AlarmActivity.missionId == id) {
            // 같은 알람의 미션을 푸는 중이면 처음으로 되돌리지 않고 그대로 이어 가요
            ring = false;
        }
        if (ring && "ring".equals(mode) && Alarms.hasPending(c, id, "check")) {
            // 방금 이 알람을 끄고 '깨어 있어요?'를 기다리는 중이면 새로 울리지 않아요(대답이 없으면 그쪽이 다시 울려요)
            ring = false;
        }
        if (ring && !Alarms.isTest(mode) && Alarms.sleptToday(c, id)) ring = false;   // 오늘은 그냥 잘래요
        if (ring && "ring".equals(mode)) {
            Alarms.clearPending(c, id);   // 다음 시각이 울리면 남은 다시 울림·깨어 있어요? 는 필요 없어요
            if (al.stopRest && Alarms.upToday(c, id)) ring = false;
            else if ("diary".equals(al.skip) && Plan.diaryWritten(c, diaryDate())) ring = false;
            else if ("study".equals(al.skip) && Plan.readingDone(c, Data.today())) ring = false;
            if (al.days == 0) {   // 한 번만 울리는 알람은 끄기
                al.on = false;
                Alarms.put(c, al);
            }
        }
        if (ring) {
            Intent svc = new Intent(c, AlarmService.class).setAction(AlarmService.ACTION_RING)
                    .putExtra("id", id).putExtra("min", min).putExtra("mode", mode);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) c.startForegroundService(svc);
                else c.startService(svc);
            } catch (RuntimeException e) {
                Updater.post(c, al.title() + " " + Alarms.hm(min), "알람을 울리지 못했어요. 위젯 앱의 알람 탭을 열어 권한을 확인해 주세요", null);
            }
        }
        Alarms.schedule(c);
        Render.updateAll(c);
    }

    /** 폰을 다시 켰거나 시간·시간대가 바뀌면 다시 예약해요 (시스템만 보내는 방송). */
    public static class Boot extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent intent) {
            Alarms.schedule(c);
            Render.updateAll(c);
        }
    }

    /** 밤 12시가 지나 새벽 4시 전이면 어제 일기로 봐요. */
    static String diaryDate() {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        if (cal.get(java.util.Calendar.HOUR_OF_DAY) < 4) cal.add(java.util.Calendar.DAY_OF_MONTH, -1);
        return Alarms.ymd(cal);
    }
}
