package com.scripting404.keyboardoverlay.shizuku;

import com.scripting404.keyboardoverlay.shizuku.IMouseEventCallback;

interface IMouseInputService {
    void registerCallback(IMouseEventCallback callback);
    void unregisterCallback(IMouseEventCallback callback);
    boolean isReading();
    void destroy();
}
