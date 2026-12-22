package com.hihonor.screenrecorder.options;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.hihonor.screenrecorder.ScreenRecordService;
import com.hihonor.uikit.hnlistpopupwindow.data.ListItemData$RightIconType;
import com.hihonor.uikit.hnlistpopupwindow.widget.follow.HnSelectionActionView;
import com.hihonor.uikit.hnlistpopupwindow.widget.m;

import java.util.ArrayList;

import h1.a;
import i1.c;

/** Adds "Frame rate" and "Bitrate" below "Video quality", built from the page's own row and divider views. */
public final class OptionRows {
    private static final int LAYOUT_SETTINGS = 0x7f0c00c3;       // layout/more_setting
    private static final int ID_SPEAKER_ROW = 0x7f09019f;        // First row of the card that has a divider
    private static final int ID_QUALITY_ROW = 0x7f090199;        // id/item_clarity
    private static final int ID_ROW_TITLE = 0x7f09007a;          // id/clarity_title
    private static final int ID_ROW_MENU = 0x7f0900bc;           // id/follow_menu
    private static final int COLOR_ACCENT = 0x7f06013f;          // color/magic_accent
    private static final int TEXT_NEXT_RECORDING = 0x7f100022;   // string/clarity_modification

    private OptionRows() {
    }

    public static void add(Activity activity) {
        LinearLayout card = (LinearLayout) activity.findViewById(ID_QUALITY_ROW).getParent();
        card.setOrientation(LinearLayout.VERTICAL);
        for (RecordOption option : RecordOption.values()) {
            View page = activity.getLayoutInflater().inflate(LAYOUT_SETTINGS, null);
            ViewGroup dividedCard = (ViewGroup) page.findViewById(ID_SPEAKER_ROW).getParent();
            move(dividedCard.getChildAt(1), card);
            View row = page.findViewById(ID_QUALITY_ROW);
            move(row, card);
            bind(activity, row, option);
        }
    }

    private static void move(View view, ViewGroup target) {
        ((ViewGroup) view.getParent()).removeView(view);
        target.addView(view);
    }

    private static void bind(Activity activity, View row, RecordOption option) {
        TextView title = row.findViewById(ID_ROW_TITLE);
        title.setText(option.title);
        title.setSingleLine(false);
        HnSelectionActionView menu = row.findViewById(ID_ROW_MENU);
        // The ids stay unique in the page, so findViewById() in the stock code keeps finding "Video quality".
        row.setId(View.generateViewId());
        title.setId(View.generateViewId());
        menu.setId(View.generateViewId());
        menu.b(items(activity, option));
        menu.c(option.selected(activity));
        View.OnClickListener open = view -> open(activity, menu, option);
        row.setOnClickListener(open);
        menu.setOnClickListener(open);
    }

    private static void open(Activity activity, HnSelectionActionView menu, RecordOption option) {
        ArrayList<a> items = items(activity, option);
        m adapter = new m(activity, new c() {
            @Override
            public void a(a item, int position) {
                option.select(activity, position);
                menu.c(position);
                if (ScreenRecordService.p()) {
                    Toast.makeText(activity, TEXT_NEXT_RECORDING, Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public int b() {
                return items.size();
            }

            @Override
            public a c(int position) {
                return position < 0 || position >= items.size() ? null : items.get(position);
            }
        });
        adapter.q();
        adapter.p(activity.getColor(COLOR_ACCENT));
        menu.a(adapter);
        menu.e();
    }

    private static ArrayList<a> items(Activity activity, RecordOption option) {
        ArrayList<a> items = new ArrayList<>();
        for (int position = 0; position < option.count(); position++) {
            a item = a.a(option.label(position));
            item.c = ListItemData$RightIconType.c;   // CHECKMARK
            item.d = position == option.selected(activity);
            items.add(item);
        }
        return items;
    }
}
