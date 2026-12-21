package com.scripting404.keyboardoverlay.shizuku;

import com.scripting404.keyboardoverlay.shizuku.IMouseEventCallback;

interface IMouseInputService {
    void destroy() = 16777114;
    void registerCallback(IMouseEventCallback callback) = 1;
    void unregisterCallback(IMouseEventCallback callback) = 2;
    boolean isReading() = 3;
}
