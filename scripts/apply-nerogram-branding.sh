#!/usr/bin/env bash
set -euo pipefail

# Apply the NeroGram name and a native entry point to the pinned Telegram source.
python3 - <<'PY'
from pathlib import Path
import re

root = Path(".")
strings = root / "TMessagesProj/src/main/res/values/strings.xml"
s = strings.read_text(encoding="utf-8")
for key, value in (("AppName", "NeroGram"), ("AppNameBeta", "NeroGram Beta")):
    pattern = rf'(<string\s+name="{key}"[^>]*>).*?(</string>)'
    s, count = re.subn(pattern, lambda m: m.group(1) + value + m.group(2), s, count=1, flags=re.S)
    if count != 1:
        raise SystemExit(f"Expected exactly one {key} string resource; found {count}")
strings.write_text(s, encoding="utf-8")

settings = root / "TMessagesProj/src/main/java/org/telegram/ui/SettingsActivity.java"
s = settings.read_text(encoding="utf-8")
import_line = "import org.telegram.ui.TON.TONIntroActivity;"
if import_line not in s:
    raise SystemExit("Could not find stable TONIntroActivity import anchor")
if "import org.telegram.ui.NeroGramActivity;" not in s:
    s = s.replace(import_line, import_line + "\nimport org.telegram.ui.NeroGramActivity;", 1)

row_anchor = '        items.add(UItem.asHeader(getString(R.string.SettingsHelp)));'
row = '''        items.add(SettingCell.Factory.of(26, IconBackgroundColors.PURPLE.top, IconBackgroundColors.PURPLE.bottom, R.drawable.settings_gift, "NeroGram", "Кошелёк, конкурсы и подарки"));
        items.add(UItem.asShadow(null));

'''
if 'SettingCell.Factory.of(26, IconBackgroundColors.PURPLE.top' not in s:
    if s.count(row_anchor) != 1:
        raise SystemExit("Could not find unique SettingsHelp row anchor")
    s = s.replace(row_anchor, row + row_anchor, 1)

click_anchor = '            case 25:\n                presentSettingFragment(new WalletActivity());\n                break;'
if 'case 26:' not in s:
    if s.count(click_anchor) != 1:
        raise SystemExit("Could not find unique Telegram wallet click handler")
    s = s.replace(click_anchor, click_anchor + '\n            case 26:\n                presentSettingFragment(new NeroGramActivity());\n                break;', 1)
settings.write_text(s, encoding="utf-8")
print("NeroGram labels and Settings entry applied.")
PY

cat > TMessagesProj/src/main/java/org/telegram/ui/NeroGramActivity.java <<'JAVA'
package org.telegram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/**
 * Native NeroGram feature hub. This screen deliberately does not touch Telegram Stars,
 * Premium, MTProto credentials, or Telegram account authorization.
 */
public class NeroGramActivity extends BaseFragment {

    @Override
    public View createView(Context context) {
        FrameLayout frame = new FrameLayout(context);
        frame.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));

        simpleActionBar.setTitle("NeroGram");
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        leftButtonIsBack = true;
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });
        frame.addView(simpleActionBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(22), AndroidUtilities.dp(20), AndroidUtilities.dp(24));

        TextView heading = makeText(context, "Возможности NeroGram", 22, true);
        content.addView(heading, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        TextView intro = makeText(context, "Дополнительные функции поверх Telegram. Ваши чаты, звонки, Telegram Stars и Premium остаются функциями Telegram.", 14, false);
        intro.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        content.addView(intro, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

        addSection(context, content, "Кошелёк NeroGram", "Внутренние монеты NeroGram и история операций. Не являются Telegram Stars и не конвертируются в них.");
        addSection(context, content, "Конкурсы", "Участие в активных конкурсах и просмотр результатов.");
        addSection(context, content, "Подарки NeroGram", "Отдельные коллекционные предметы NeroGram, не смешанные с подарками Telegram.");
        addSection(context, content, "OWNER", "Управление монетами, конкурсами и модерацией будет доступно только после серверной проверки прав владельца.");

        TextView status = makeText(context, "Подключение к серверу NeroGram ещё не настроено. Баланс и действия пока не загружаются.", 13, false);
        status.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        status.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14));
        status.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(12), Theme.getColor(Theme.key_windowBackgroundGray)));
        content.addView(status, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));

        FrameLayout.LayoutParams contentParams = LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP);
        contentParams.topMargin = AndroidUtilities.dp(56);
        frame.addView(content, contentParams);
        fragmentView = frame;
        return frame;
    }

    private static void addSection(Context context, LinearLayout parent, String title, String description) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(13), AndroidUtilities.dp(14), AndroidUtilities.dp(13));
        card.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), Theme.getColor(Theme.key_windowBackgroundGray)));
        TextView titleView = makeText(context, title, 16, true);
        TextView descriptionView = makeText(context, description, 13, false);
        descriptionView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        card.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        card.addView(descriptionView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 5, 0, 0));
        parent.addView(card, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));
    }

    private static TextView makeText(Context context, String value, int size, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        if (bold) {
            view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        return view;
    }
}
JAVA
