package dev.murph.aurora;

import android.service.dreams.DreamService;
import android.view.KeyEvent;

/**
 * Aurora screensaver as a standard Android DreamService.
 * No app permissions are requested; the service only accepts binding from the
 * system (android.permission.BIND_DREAM_SERVICE).
 */
public final class AuroraDreamService extends DreamService {
    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setFullscreen(true);
        setInteractive(false);
        setContentView(new DreamView(this, false));
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            wakeUp();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
}
