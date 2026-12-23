package pl.mocor.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.view.KeyEvent;

public class ButtonReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        KeyEvent e = i.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
        if (e != null && e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
            Player.get(c).button(e.getKeyCode());
        if (isOrderedBroadcast()) abortBroadcast();
    }
}
