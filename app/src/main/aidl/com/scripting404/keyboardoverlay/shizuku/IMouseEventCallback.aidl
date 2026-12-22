package com.scripting404.keyboardoverlay.shizuku;

interface IMouseEventCallback {
    void onButton(int code, boolean down);
    void onScroll(int deltaSteps);
    void onError(String message);
    void onKey(int linuxCode, boolean down);
}
