package com.amni.drive.weather;
public final class WeatherNow {
    public final int tempF;
    public final int code;
    public final int windMph;
    public final int humidity;
    public final Wx wx;
    public final String emoji;
    public final String label;
    public WeatherNow(int tempF, int code, int windMph, int humidity) {
        this.tempF = tempF;
        this.code = code;
        this.windMph = windMph;
        this.humidity = humidity;
        this.wx = code == 0 ? Wx.CLEAR : (code >= 1 && code <= 3) ? Wx.CLOUDS : (code == 45 || code == 48) ? Wx.FOG : ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) ? Wx.RAIN : ((code >= 71 && code <= 77) || code == 85 || code == 86) ? Wx.SNOW : (code == 95) ? Wx.THUNDER : (code == 96 || code == 99) ? Wx.HAIL : Wx.NONE;
        this.emoji = this.wx == Wx.CLEAR ? "CLR" : this.wx == Wx.CLOUDS ? "CLD" : this.wx == Wx.FOG ? "FOG" : this.wx == Wx.RAIN ? "RN" : this.wx == Wx.THUNDER ? "STM" : this.wx == Wx.SNOW ? "SNW" : this.wx == Wx.HAIL ? "HL" : "--";
        this.label = this.wx == Wx.CLEAR ? "Clear" : this.wx == Wx.CLOUDS ? "Cloudy" : this.wx == Wx.FOG ? "Fog" : this.wx == Wx.RAIN ? "Rain" : this.wx == Wx.THUNDER ? "Storm" : this.wx == Wx.SNOW ? "Snow" : this.wx == Wx.HAIL ? "Hail" : "Weather";
    }
}
