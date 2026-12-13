package com.amni.drive.gate;
public enum AppCategory {
    VIDEO(true), GAME(true), INTERACTIVE(true), NAV(false), MEDIA(false), COMMS(false), SAFE(false);
    public final boolean distracting;
    AppCategory(boolean distracting) { this.distracting = distracting; }
}
