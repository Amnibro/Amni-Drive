#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
extern int amni_he_stub_main(int argc, char **argv);
__attribute__((constructor)) static void amni_drive_he_ctor(void) {
    char *av[2] = { "amni_drive_he", NULL };
    amni_he_stub_main(1, av);
}
extern int32_t he_drive_gate(int32_t drive_state, int32_t gate_on, int32_t passenger, int32_t category);
extern double he_drive_haversine(double lat1, double lon1, double lat2, double lon2);
extern float he_drive_bearing(double lat1, double lon1, double lat2, double lon2);
extern uint32_t he_drive_palette_color(int32_t preset_idx, int32_t slot, uint32_t custom_acc, int32_t high_contrast);
extern float he_drive_type_metric(float screen_w, float screen_h, float user_scale, int32_t slot);
extern float he_drive_text_dp(float sp, float user_scale);
extern int64_t he_drive_cockpit_valid(float screen_w, float screen_h, float user_scale, int32_t layout_id, int32_t dock_mode, int32_t swap);
extern int32_t he_drive_scrub_buf(uint64_t in_ptr, int32_t in_len, uint64_t out_ptr, int32_t out_cap);
extern int32_t he_drive_load_font(uint64_t font_ptr, int32_t font_len);
extern int32_t he_drive_render_rgba(uint64_t out_ptr, int32_t w, int32_t h, int32_t preset_idx, int32_t layout_id, int32_t dock_mode, int32_t speed_mph, int32_t temp_f, int32_t active_btn, float roll_deg);
extern int32_t he_drive_drum_step(float angle_deg, float vel_deg, float dt, int32_t dragging, uint64_t out_ptr);
extern int32_t he_drive_ui_init(int32_t preset_idx, int32_t layout_id, int32_t dock_mode, int32_t onboarded);
extern int32_t he_drive_ui_set_insets(int32_t top, int32_t bottom);
extern int32_t he_drive_ui_set_telemetry(int32_t speed_mph, int32_t temp_f, int32_t bt_on, int32_t playing, int32_t map_ok, int32_t wireless_on, int32_t ota_avail);
extern int32_t he_drive_ui_set_live(int32_t progress_permille, int32_t bearing_deg, int32_t flags);
extern int32_t he_drive_ui_set_text(int32_t slot, uint64_t ptr, int32_t len);
extern int32_t he_drive_ui_touch(int32_t action, float x, float y, float w, float h);
extern int32_t he_drive_ui_tick(float dt);
extern int32_t he_drive_ui_render(uint64_t out_ptr, int32_t w, int32_t h);
extern int32_t he_drive_ui_poll_action(void);
extern int32_t he_drive_ui_get_pref(int32_t slot);
extern int32_t he_drive_ui_set_prefs(int32_t preset_idx, int32_t layout_id, int32_t dock_mode);
extern float he_drive_norm_deg(float deg);
extern float he_drive_angle_delta(float from_deg, float to_deg);
extern int32_t he_drive_cardinal_idx(float deg);
extern int32_t he_drive_heading_step(int32_t flags_in, float held, float bearing, float speed, float compass, float enter, float exit, float gain, float jump, uint64_t out_ptr);
extern int32_t he_drive_map_embed_overlaps(int32_t w_px, int32_t h_px, int32_t dpi);
extern int32_t he_drive_map_embed_dpi(int32_t w_px, int32_t h_px, int32_t device_dpi);
extern int32_t he_drive_phone_tile_dpi(int32_t w, int32_t h);
extern int32_t he_drive_map_pane_state(int32_t has_map, int32_t drawn, int32_t on_car, int32_t stuck);
extern int32_t he_drive_real_app_mode(int32_t installed, int32_t embed_capable, int32_t engine_ready);
extern int32_t he_drive_narration_route(int32_t car_audio, uint64_t types_ptr, int32_t count);
extern int32_t he_drive_narration_verdict(int32_t enabled, int32_t phone_ui, int32_t car_session, int32_t route, int32_t ringer_mode);
extern int32_t he_drive_narration_focus_granted(int32_t result);
extern int32_t he_drive_narration_stop_on_focus(int32_t change);
extern int32_t he_drive_auto_launch_allows(int32_t trigger, int32_t on_car, int32_t on_any_charger, int32_t on_chosen_bt, int32_t has_car_mac, int32_t mac_matches, int32_t bt_class);
extern int32_t he_drive_is_car_accessory(uint64_t mfr_ptr, int32_t mfr_len, uint64_t model_ptr, int32_t model_len);
extern int32_t he_drive_motion_step(int32_t cur_state, int32_t moving_cnt, int32_t stopped_cnt, int32_t flags, int32_t moving_samples, int32_t stopped_samples, float speed_mps, float acc_mps, float moving_thresh, float max_acc);
extern int32_t he_drive_classify_app(uint64_t pkg_ptr, int32_t pkg_len, int32_t sys_cat);
extern double he_drive_lon_to_tile_x(double lon, int32_t z);
extern double he_drive_lat_to_tile_y(double lat, int32_t z);
extern double he_drive_tile_x_to_lon(double x, int32_t z);
extern double he_drive_tile_y_to_lat(double y, int32_t z);
extern int32_t he_drive_turn_stage(double dist_m);
extern int32_t he_drive_turn_arrow_id(uint64_t type_ptr, int32_t type_len, uint64_t mod_ptr, int32_t mod_len);
extern double he_drive_point_to_seg_dist_m(double ax, double ay, double bx, double by);
extern int32_t he_drive_sanitize_name(uint64_t in_ptr, int32_t in_len, int32_t max_len, uint64_t out_ptr, int32_t out_cap);
extern float he_drive_dial_wrap(float d, int32_t n);
extern int32_t he_drive_media_progress_permille(int64_t pos_ms, int64_t dur_ms, int64_t elapsed_ms, float speed, int32_t playing);
extern int32_t he_drive_ui_set_flags(int32_t swap_map_media, int32_t focus_mode, int32_t dock_mask, int32_t high_contrast, int32_t custom_acc, int32_t embed_flags);
extern int64_t he_drive_cockpit_valid_ex(float screen_w, float screen_h, float user_scale, int32_t layout_id, int32_t dock_mode, int32_t swap, int32_t focus_mode, int32_t dock_mask);
extern int32_t he_drive_auto_night_mode(int32_t source, int32_t car_night, int32_t has_car_night, int32_t has_lux, int32_t cur_dark, float lux);
extern int32_t he_drive_car_dpi(int32_t width, int32_t height, int32_t width_margin, int32_t height_margin);
extern int32_t he_drive_auto_mute_action(int32_t connected, int32_t speakers, int32_t bt_a2dp, int32_t enabled, int32_t cur_vol, int32_t saved_vol);
extern int32_t he_drive_ui_set_font_scale(float scale);
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeGate(JNIEnv *env, jclass cls, jint ds, jint on, jint pass, jint cat) {
    (void)env; (void)cls;
    return he_drive_gate(ds, on, pass, cat);
}
JNIEXPORT jdouble JNICALL Java_com_amni_drive_helium_HeliumCore_nativeHaversine(JNIEnv *env, jclass cls, jdouble lat1, jdouble lon1, jdouble lat2, jdouble lon2) {
    (void)env; (void)cls;
    return he_drive_haversine(lat1, lon1, lat2, lon2);
}
JNIEXPORT jfloat JNICALL Java_com_amni_drive_helium_HeliumCore_nativeBearing(JNIEnv *env, jclass cls, jdouble lat1, jdouble lon1, jdouble lat2, jdouble lon2) {
    (void)env; (void)cls;
    return he_drive_bearing(lat1, lon1, lat2, lon2);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativePaletteColor(JNIEnv *env, jclass cls, jint idx, jint slot, jint custom_acc, jint hc) {
    (void)env; (void)cls;
    return (jint)he_drive_palette_color(idx, slot, (uint32_t)custom_acc, hc);
}
JNIEXPORT jfloat JNICALL Java_com_amni_drive_helium_HeliumCore_nativeTypeMetric(JNIEnv *env, jclass cls, jfloat w, jfloat h, jfloat s, jint slot) {
    (void)env; (void)cls;
    return he_drive_type_metric(w, h, s, slot);
}
JNIEXPORT jfloat JNICALL Java_com_amni_drive_helium_HeliumCore_nativeTextDp(JNIEnv *env, jclass cls, jfloat sp, jfloat s) {
    (void)env; (void)cls;
    return he_drive_text_dp(sp, s);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeCockpitValid(JNIEnv *env, jclass cls, jfloat w, jfloat h, jfloat s, jint lid, jint dock, jint swap) {
    (void)env; (void)cls;
    return (jint)he_drive_cockpit_valid(w, h, s, lid, dock, swap);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeLoadFont(JNIEnv *env, jclass cls, jbyteArray fontBytes) {
    (void)cls;
    if (!fontBytes) return 0;
    jsize n = (*env)->GetArrayLength(env, fontBytes);
    jbyte *ptr = (*env)->GetByteArrayElements(env, fontBytes, NULL);
    if (!ptr) return 0;
    int32_t ok = he_drive_load_font((uint64_t)(uintptr_t)ptr, (int32_t)n);
    (*env)->ReleaseByteArrayElements(env, fontBytes, ptr, JNI_ABORT);
    return ok;
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeScrub(JNIEnv *env, jclass cls, jbyteArray input) {
    (void)cls;
    if (!input) return NULL;
    jsize n = (*env)->GetArrayLength(env, input);
    jbyte *src = (*env)->GetByteArrayElements(env, input, NULL);
    if (!src) return NULL;
    int32_t cap = n + 256;
    uint8_t *dst = (uint8_t *)malloc((size_t)cap);
    if (!dst) {
        (*env)->ReleaseByteArrayElements(env, input, src, JNI_ABORT);
        return NULL;
    }
    int32_t out_n = he_drive_scrub_buf((uint64_t)(uintptr_t)src, (int32_t)n, (uint64_t)(uintptr_t)dst, cap);
    (*env)->ReleaseByteArrayElements(env, input, src, JNI_ABORT);
    if (out_n < 0) out_n = 0;
    if (out_n > cap) out_n = cap;
    jbyteArray res = (*env)->NewByteArray(env, out_n);
    if (res && out_n > 0) (*env)->SetByteArrayRegion(env, res, 0, out_n, (const jbyte *)dst);
    free(dst);
    return res;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeRenderRgba(JNIEnv *env, jclass cls, jobject directBuf, jint w, jint h, jint presetIdx, jint layoutId, jint dockMode, jint speedMph, jint tempF, jint activeBtn, jfloat rollDeg) {
    (void)cls;
    void *ptr = (*env)->GetDirectBufferAddress(env, directBuf);
    jlong cap = (*env)->GetDirectBufferCapacity(env, directBuf);
    if (!ptr || w <= 0 || h <= 0 || cap < (jlong)w * (jlong)h * 4LL) return 0;
    return he_drive_render_rgba((uint64_t)(uintptr_t)ptr, w, h, presetIdx, layoutId, dockMode, speedMph, tempF, activeBtn, rollDeg);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeDrumStep(JNIEnv *env, jclass cls, jfloat angleDeg, jfloat velDeg, jfloat dt, jint dragging, jfloatArray outState) {
    (void)cls;
    uint8_t raw[12];
    memset(raw, 0, sizeof(raw));
    int32_t idx = he_drive_drum_step(angleDeg, velDeg, dt, dragging, (uint64_t)(uintptr_t)raw);
    if (outState && (*env)->GetArrayLength(env, outState) >= 2) {
        float vals[2];
        memcpy(&vals[0], raw, 4);
        memcpy(&vals[1], raw + 4, 4);
        (*env)->SetFloatArrayRegion(env, outState, 0, 2, vals);
    }
    return idx;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiInit(JNIEnv *env, jclass cls, jint presetIdx, jint layoutId, jint dockMode, jint onboarded) {
    (void)env; (void)cls;
    return he_drive_ui_init(presetIdx, layoutId, dockMode, onboarded);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiSetInsets(JNIEnv *env, jclass cls, jint top, jint bottom) {
    (void)env; (void)cls;
    return he_drive_ui_set_insets(top, bottom);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiSetTelemetry(JNIEnv *env, jclass cls, jint speedMph, jint tempF, jint btOn, jint playing, jint mapOk, jint wirelessOn, jint otaAvail) {
    (void)env; (void)cls;
    return he_drive_ui_set_telemetry(speedMph, tempF, btOn, playing, mapOk, wirelessOn, otaAvail);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiSetLive(JNIEnv *env, jclass cls, jint progress, jint bearing, jint flags) {
    (void)env; (void)cls;
    return he_drive_ui_set_live(progress, bearing, flags);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiSetText(JNIEnv *env, jclass cls, jint slot, jbyteArray bytes) {
    (void)cls;
    if (!bytes) return he_drive_ui_set_text(slot, 0, 0);
    jsize n = (*env)->GetArrayLength(env, bytes);
    jbyte *ptr = (*env)->GetByteArrayElements(env, bytes, NULL);
    if (!ptr) return 0;
    int32_t r = he_drive_ui_set_text(slot, (uint64_t)(uintptr_t)ptr, (int32_t)n);
    (*env)->ReleaseByteArrayElements(env, bytes, ptr, JNI_ABORT);
    return r;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiTouch(JNIEnv *env, jclass cls, jint action, jfloat x, jfloat y, jfloat w, jfloat h) {
    (void)env; (void)cls;
    return he_drive_ui_touch(action, x, y, w, h);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiTick(JNIEnv *env, jclass cls, jfloat dt) {
    (void)env; (void)cls;
    return he_drive_ui_tick(dt);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiRender(JNIEnv *env, jclass cls, jobject directBuf, jint w, jint h) {
    (void)cls;
    void *ptr = (*env)->GetDirectBufferAddress(env, directBuf);
    jlong cap = (*env)->GetDirectBufferCapacity(env, directBuf);
    if (!ptr || w <= 0 || h <= 0 || cap < (jlong)w * (jlong)h * 4LL) return 0;
    return he_drive_ui_render((uint64_t)(uintptr_t)ptr, w, h);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiPollAction(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    return he_drive_ui_poll_action();
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiGetPref(JNIEnv *env, jclass cls, jint slot) {
    (void)env; (void)cls;
    return he_drive_ui_get_pref(slot);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiSetPrefs(JNIEnv *env, jclass cls, jint presetIdx, jint layoutId, jint dockMode) {
    (void)env; (void)cls;
    return he_drive_ui_set_prefs(presetIdx, layoutId, dockMode);
}
JNIEXPORT jfloat JNICALL Java_com_amni_drive_helium_HeliumCore_nativeNormDeg(JNIEnv *env, jclass cls, jfloat deg) {
    (void)env; (void)cls;
    return he_drive_norm_deg(deg);
}
JNIEXPORT jfloat JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAngleDelta(JNIEnv *env, jclass cls, jfloat fromDeg, jfloat toDeg) {
    (void)env; (void)cls;
    return he_drive_angle_delta(fromDeg, toDeg);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeCardinalIdx(JNIEnv *env, jclass cls, jfloat deg) {
    (void)env; (void)cls;
    return he_drive_cardinal_idx(deg);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeHeadingStep(JNIEnv *env, jclass cls, jint flagsIn, jfloat held, jfloat bearing, jfloat speed, jfloat compass, jfloat enter, jfloat exit, jfloat gain, jfloat jump, jfloatArray outHeld) {
    (void)cls;
    uint8_t raw[4];
    memset(raw, 0, sizeof(raw));
    int32_t res = he_drive_heading_step(flagsIn, held, bearing, speed, compass, enter, exit, gain, jump, (uint64_t)(uintptr_t)raw);
    if (outHeld && (*env)->GetArrayLength(env, outHeld) >= 1) {
        float val = 0.0f;
        memcpy(&val, raw, 4);
        (*env)->SetFloatArrayRegion(env, outHeld, 0, 1, &val);
    }
    return res;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeMapEmbedOverlaps(JNIEnv *env, jclass cls, jint wPx, jint hPx, jint dpi) {
    (void)env; (void)cls;
    return he_drive_map_embed_overlaps(wPx, hPx, dpi);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeMapEmbedDpi(JNIEnv *env, jclass cls, jint wPx, jint hPx, jint deviceDpi) {
    (void)env; (void)cls;
    return he_drive_map_embed_dpi(wPx, hPx, deviceDpi);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativePhoneTileDpi(JNIEnv *env, jclass cls, jint w, jint h) {
    (void)env; (void)cls;
    return he_drive_phone_tile_dpi(w, h);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeMapPaneState(JNIEnv *env, jclass cls, jint hasMap, jint drawn, jint onCar, jint stuck) {
    (void)env; (void)cls;
    return he_drive_map_pane_state(hasMap, drawn, onCar, stuck);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeRealAppMode(JNIEnv *env, jclass cls, jint installed, jint embedCapable, jint engineReady) {
    (void)env; (void)cls;
    return he_drive_real_app_mode(installed, embedCapable, engineReady);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeNarrationRoute(JNIEnv *env, jclass cls, jint carAudio, jintArray outputTypes) {
    (void)cls;
    if (!outputTypes) return he_drive_narration_route(carAudio, 0, 0);
    jsize n = (*env)->GetArrayLength(env, outputTypes);
    if (n <= 0) return he_drive_narration_route(carAudio, 0, 0);
    jint *ptr = (*env)->GetIntArrayElements(env, outputTypes, NULL);
    if (!ptr) return he_drive_narration_route(carAudio, 0, 0);
    int32_t r = he_drive_narration_route(carAudio, (uint64_t)(uintptr_t)ptr, (int32_t)n);
    (*env)->ReleaseIntArrayElements(env, outputTypes, ptr, JNI_ABORT);
    return r;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeNarrationVerdict(JNIEnv *env, jclass cls, jint enabled, jint phoneUi, jint carSession, jint route, jint ringerMode) {
    (void)env; (void)cls;
    return he_drive_narration_verdict(enabled, phoneUi, carSession, route, ringerMode);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeNarrationFocusGranted(JNIEnv *env, jclass cls, jint result) {
    (void)env; (void)cls;
    return he_drive_narration_focus_granted(result);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeNarrationStopOnFocus(JNIEnv *env, jclass cls, jint change) {
    (void)env; (void)cls;
    return he_drive_narration_stop_on_focus(change);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAutoLaunchAllows(JNIEnv *env, jclass cls, jint trigger, jint onCar, jint onAnyCharger, jint onChosenBt, jint hasCarMac, jint macMatches, jint btClass) {
    (void)env; (void)cls;
    return he_drive_auto_launch_allows(trigger, onCar, onAnyCharger, onChosenBt, hasCarMac, macMatches, btClass);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeIsCarAccessory(JNIEnv *env, jclass cls, jbyteArray mfr, jbyteArray model) {
    (void)cls;
    if (!mfr || !model) return 0;
    jsize n1 = (*env)->GetArrayLength(env, mfr);
    jsize n2 = (*env)->GetArrayLength(env, model);
    jbyte *p1 = (*env)->GetByteArrayElements(env, mfr, NULL);
    jbyte *p2 = (*env)->GetByteArrayElements(env, model, NULL);
    int32_t r = (p1 && p2) ? he_drive_is_car_accessory((uint64_t)(uintptr_t)p1, (int32_t)n1, (uint64_t)(uintptr_t)p2, (int32_t)n2) : 0;
    if (p1) (*env)->ReleaseByteArrayElements(env, mfr, p1, JNI_ABORT);
    if (p2) (*env)->ReleaseByteArrayElements(env, model, p2, JNI_ABORT);
    return r;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeMotionStep(JNIEnv *env, jclass cls, jint curState, jint movingCnt, jint stoppedCnt, jint flags, jint movingSamples, jint stoppedSamples, jfloat speedMps, jfloat accMps, jfloat movingThresh, jfloat maxAcc) {
    (void)env; (void)cls;
    return he_drive_motion_step(curState, movingCnt, stoppedCnt, flags, movingSamples, stoppedSamples, speedMps, accMps, movingThresh, maxAcc);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeClassifyApp(JNIEnv *env, jclass cls, jbyteArray pkg, jint sysCat) {
    (void)cls;
    if (!pkg) return 6;
    jsize n = (*env)->GetArrayLength(env, pkg);
    jbyte *p = (*env)->GetByteArrayElements(env, pkg, NULL);
    if (!p) return 6;
    int32_t r = he_drive_classify_app((uint64_t)(uintptr_t)p, (int32_t)n, sysCat);
    (*env)->ReleaseByteArrayElements(env, pkg, p, JNI_ABORT);
    return r;
}
JNIEXPORT jdouble JNICALL Java_com_amni_drive_helium_HeliumCore_nativeLonToTileX(JNIEnv *env, jclass cls, jdouble lon, jint z) {
    (void)env; (void)cls;
    return he_drive_lon_to_tile_x(lon, z);
}
JNIEXPORT jdouble JNICALL Java_com_amni_drive_helium_HeliumCore_nativeLatToTileY(JNIEnv *env, jclass cls, jdouble lat, jint z) {
    (void)env; (void)cls;
    return he_drive_lat_to_tile_y(lat, z);
}
JNIEXPORT jdouble JNICALL Java_com_amni_drive_helium_HeliumCore_nativeTileXToLon(JNIEnv *env, jclass cls, jdouble x, jint z) {
    (void)env; (void)cls;
    return he_drive_tile_x_to_lon(x, z);
}
JNIEXPORT jdouble JNICALL Java_com_amni_drive_helium_HeliumCore_nativeTileYToLat(JNIEnv *env, jclass cls, jdouble y, jint z) {
    (void)env; (void)cls;
    return he_drive_tile_y_to_lat(y, z);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeTurnStage(JNIEnv *env, jclass cls, jdouble distM) {
    (void)env; (void)cls;
    return he_drive_turn_stage(distM);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeTurnArrowId(JNIEnv *env, jclass cls, jbyteArray stepType, jbyteArray modifier) {
    (void)cls;
    jsize n1 = stepType ? (*env)->GetArrayLength(env, stepType) : 0;
    jsize n2 = modifier ? (*env)->GetArrayLength(env, modifier) : 0;
    jbyte *p1 = (stepType && n1 > 0) ? (*env)->GetByteArrayElements(env, stepType, NULL) : NULL;
    jbyte *p2 = (modifier && n2 > 0) ? (*env)->GetByteArrayElements(env, modifier, NULL) : NULL;
    int32_t r = he_drive_turn_arrow_id((uint64_t)(uintptr_t)p1, (int32_t)n1, (uint64_t)(uintptr_t)p2, (int32_t)n2);
    if (p1) (*env)->ReleaseByteArrayElements(env, stepType, p1, JNI_ABORT);
    if (p2) (*env)->ReleaseByteArrayElements(env, modifier, p2, JNI_ABORT);
    return r;
}
JNIEXPORT jdouble JNICALL Java_com_amni_drive_helium_HeliumCore_nativePointToSegDistM(JNIEnv *env, jclass cls, jdouble ax, jdouble ay, jdouble bx, jdouble by) {
    (void)env; (void)cls;
    return he_drive_point_to_seg_dist_m(ax, ay, bx, by);
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeSanitizeName(JNIEnv *env, jclass cls, jbyteArray input, jint maxLen) {
    (void)cls;
    if (!input) return NULL;
    jsize n = (*env)->GetArrayLength(env, input);
    jbyte *src = (*env)->GetByteArrayElements(env, input, NULL);
    if (!src) return NULL;
    int32_t cap = (maxLen > 0 ? maxLen : n) + 64;
    uint8_t *dst = (uint8_t *)malloc((size_t)cap);
    if (!dst) {
        (*env)->ReleaseByteArrayElements(env, input, src, JNI_ABORT);
        return NULL;
    }
    int32_t out_n = he_drive_sanitize_name((uint64_t)(uintptr_t)src, (int32_t)n, maxLen, (uint64_t)(uintptr_t)dst, cap);
    (*env)->ReleaseByteArrayElements(env, input, src, JNI_ABORT);
    if (out_n < 0) out_n = 0;
    if (out_n > cap) out_n = cap;
    jbyteArray res = (*env)->NewByteArray(env, out_n);
    if (res && out_n > 0) (*env)->SetByteArrayRegion(env, res, 0, out_n, (const jbyte *)dst);
    free(dst);
    return res;
}
JNIEXPORT jfloat JNICALL Java_com_amni_drive_helium_HeliumCore_nativeDialWrap(JNIEnv *env, jclass cls, jfloat d, jint n) {
    (void)env; (void)cls;
    return he_drive_dial_wrap(d, n);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeMediaProgressPermille(JNIEnv *env, jclass cls, jlong posMs, jlong durMs, jlong elapsedMs, jfloat speed, jint playing) {
    (void)env; (void)cls;
    return he_drive_media_progress_permille(posMs, durMs, elapsedMs, speed, playing);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiSetFlags(JNIEnv *env, jclass cls, jint swap, jint focus, jint dockMask, jint hc, jint customAcc, jint embedFlags) {
    (void)env; (void)cls;
    return he_drive_ui_set_flags(swap, focus, dockMask, hc, customAcc, embedFlags);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeCockpitValidEx(JNIEnv *env, jclass cls, jfloat w, jfloat h, jfloat s, jint lid, jint dock, jint swap, jint focus, jint dockMask) {
    (void)env; (void)cls;
    return (jint)he_drive_cockpit_valid_ex(w, h, s, lid, dock, swap, focus, dockMask);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAutoNightMode(JNIEnv *env, jclass cls, jint source, jint carNight, jint hasCarNight, jint hasLux, jint curDark, jfloat lux) {
    (void)env; (void)cls;
    return he_drive_auto_night_mode(source, carNight, hasCarNight, hasLux, curDark, lux);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeCarDpi(JNIEnv *env, jclass cls, jint w, jint h, jint wm, jint hm) {
    (void)env; (void)cls;
    return he_drive_car_dpi(w, h, wm, hm);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAutoMuteAction(JNIEnv *env, jclass cls, jint connected, jint speakers, jint btA2dp, jint enabled, jint curVol, jint savedVol) {
    (void)env; (void)cls;
    return he_drive_auto_mute_action(connected, speakers, btA2dp, enabled, curVol, savedVol);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiSetFontScale(JNIEnv *env, jclass cls, jfloat scale) {
    (void)env; (void)cls;
    return he_drive_ui_set_font_scale(scale);
}
