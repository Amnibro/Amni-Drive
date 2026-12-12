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
extern int32_t he_drive_ui_render_inset(uint64_t out_ptr, int32_t w, int32_t h, int32_t top, int32_t bottom);
extern int32_t he_drive_ui_set_art(uint64_t ptr, int32_t w, int32_t h);
extern int32_t he_drive_media_key_action(int32_t keycode);
extern int32_t he_drive_auto_play_decide(int32_t enabled, int32_t has_pkg, int32_t playing, int32_t since_s);
extern int32_t he_drive_media_pick(int32_t chosen, int32_t count, int32_t playing_mask);
extern int32_t he_drive_media_resolve(int32_t action, int32_t playing);
extern int32_t he_drive_disconnect_pause(int32_t kind, int32_t major_class);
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
extern int32_t he_drive_ui_open_settings(int32_t tab);
extern int32_t he_drive_ui_open_tile(int32_t app_idx);
extern int32_t he_drive_ui_get_search(uint64_t out_ptr, int32_t out_cap);
extern int32_t he_drive_aa_frame_encode(int32_t channel, int32_t flags, uint64_t in_ptr, int32_t in_len, uint64_t out_ptr, int32_t out_cap);
extern int64_t he_drive_aa_frame_decode_hdr(uint64_t in_ptr, int32_t in_len);
extern int32_t he_drive_aa_touch_encode(int32_t action, float x, float y, int32_t ptr_id, uint64_t out_ptr, int32_t out_cap);
extern int32_t he_drive_aap_frame_flags(int32_t bulk, int32_t encrypted, int32_t control);
extern int32_t he_drive_aap_capped_version(int32_t major, int32_t minor);
extern int32_t he_drive_aap_encode_msg(int32_t channel, int32_t flags, int32_t msg_id, uint64_t in_ptr, int32_t in_len, uint64_t out_ptr, int32_t out_cap);
extern int64_t he_drive_aap_parse_hdr(uint64_t in_ptr, int32_t in_len, int32_t offset);
extern int32_t he_drive_aap_map_touch_action(int32_t act);
extern int32_t he_drive_aap_parse_media_ack(uint64_t in_ptr, int32_t in_len);
extern int32_t he_drive_aap_parse_first_varint1(uint64_t in_ptr, int32_t in_len);
extern int32_t he_drive_aap_select_video_cfg(uint64_t w_ptr, uint64_t h_ptr, uint64_t fps_ptr, int32_t count);
extern int32_t he_drive_aap_build_channel_open(int32_t channel_id, int32_t priority, uint64_t out_ptr, int32_t out_cap);
extern int32_t he_drive_aap_build_sensor_start(int32_t sensor_type, int32_t period_ms, uint64_t out_ptr, int32_t out_cap);
extern int32_t he_drive_aap_build_bt_pairing(int32_t status, int32_t already_paired, uint64_t out_ptr, int32_t out_cap);
extern int32_t he_drive_waa_encode_frame(int32_t msg_id, uint64_t in_ptr, int32_t in_len, uint64_t out_ptr, int32_t out_cap);
extern int64_t he_drive_waa_decode_hdr(uint64_t in_ptr, int32_t in_len);
extern int32_t he_drive_link_encode_frame(int32_t msg_type, uint64_t in_ptr, int32_t in_len, uint64_t out_ptr, int32_t out_cap);
extern int64_t he_drive_link_decode_hdr(uint64_t in_ptr, int32_t in_len);
extern int32_t he_drive_aa_session_next_state(int32_t cur, int32_t ev);
extern int32_t he_drive_turn_phrase(uint64_t type_ptr, int32_t type_len, uint64_t mod_ptr, int32_t mod_len, uint64_t road_ptr, int32_t road_len, uint64_t out_ptr, int32_t out_cap);
extern int32_t he_drive_dist_text(double meters, uint64_t out_ptr, int32_t out_cap);
extern int32_t he_drive_dist_spoken(double meters, uint64_t out_ptr, int32_t out_cap);
extern double he_drive_polyline_dist_m(uint64_t coords_ptr, int32_t point_count, double lat, double lon);
extern int32_t he_drive_is_drm_streaming_pkg(uint64_t pkg_ptr, int32_t pkg_len);
extern int32_t he_drive_web_app_id_for_pkg(uint64_t pkg_ptr, int32_t pkg_len);
extern int32_t he_drive_clean_chrome_ua(uint64_t in_ptr, int32_t in_len, uint64_t out_ptr, int32_t out_cap);
extern int32_t he_drive_settings_query_match(uint64_t q_ptr, int32_t q_len, uint64_t hay_ptr, int32_t hay_len);
extern int32_t he_drive_ui_select(int32_t slot);
extern int32_t he_drive_ui_open_tutorial(void);
extern int32_t he_drive_adb_is_local_ip(uint64_t cand_ptr, int32_t cand_len, uint64_t csv_ptr, int32_t csv_len);
extern int32_t he_drive_adb_pick_port(int32_t tls_port, int32_t tcp_port, int32_t saved_port);
extern int32_t he_drive_media_play_fallback(int32_t bridged, int32_t has_preferred, int32_t has_installed);
extern int32_t he_drive_tile_open_decide(int32_t is_map, int32_t is_drm, int32_t has_web, int32_t is_audio, int32_t engine_ready, int32_t car_mode);
extern int32_t he_drive_voice_intent_kind(uint64_t in_ptr, int32_t in_len);
extern int32_t he_drive_voice_intent_query(uint64_t in_ptr, int32_t in_len, uint64_t out_ptr, int32_t out_cap);
extern int32_t he_drive_ota_banner_state(int32_t downloading, int32_t has_pending, int32_t has_notice, int32_t actionable);
extern int32_t he_drive_aap_should_open_audio_sink(int32_t usb_audio_armed);
extern int32_t he_drive_aap_audio_focus_reply(int32_t usb_audio_armed, int32_t requested_focus);
extern int32_t he_drive_is_system_non_media_pkg(uint64_t pkg_ptr, int32_t pkg_len);
extern int32_t he_drive_bt_audio_connected(uint64_t types_ptr, int32_t count, int32_t profile_mask, int32_t legacy_flags);
extern int32_t he_drive_disconnect_pause_bt(int32_t kind, int32_t major_class, int32_t bt_audio_active, int32_t usb_audio_streaming);
extern int32_t he_drive_virtual_display_flag_tier(int32_t sdk, int32_t tier);
extern int32_t he_drive_angel_version_usable(int32_t version, int32_t min_compat);
extern int32_t he_drive_embed_mask_for_slots(int32_t map_ready, int32_t media_ready);
extern float he_drive_clamp_touch_coord(float pos, float origin, float span, int32_t target_px);
extern int32_t he_drive_adb_wifi_available(int32_t has_wifi_any_net, int32_t active_wifi, int32_t wifi_mgr_on);
extern int32_t he_drive_adb_should_upgrade_angel(int32_t cur_ver, int32_t target_ver, int32_t min_compat, int32_t has_wifi, int32_t wireless_on, int32_t tcp_5555);
extern int32_t he_drive_adb_extract_port(uint64_t in_ptr, int32_t in_len);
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
static jbyteArray mk_jbytes(JNIEnv *env, const uint8_t *buf, int32_t n) {
    if (n < 0) n = 0;
    jbyteArray res = (*env)->NewByteArray(env, n);
    if (res && n > 0) (*env)->SetByteArrayRegion(env, res, 0, n, (const jbyte *)buf);
    return res;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiOpenSettings(JNIEnv *env, jclass cls, jint tab) {
    (void)env; (void)cls;
    return he_drive_ui_open_settings(tab);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiOpenTile(JNIEnv *env, jclass cls, jint appIdx) {
    (void)env; (void)cls;
    return he_drive_ui_open_tile(appIdx);
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiGetSearch(JNIEnv *env, jclass cls) {
    (void)cls;
    uint8_t dst[256];
    int32_t n = he_drive_ui_get_search((uint64_t)(uintptr_t)dst, (int32_t)sizeof(dst));
    if (n > (int32_t)sizeof(dst)) n = (int32_t)sizeof(dst);
    return mk_jbytes(env, dst, n);
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAaFrameEncode(JNIEnv *env, jclass cls, jint ch, jint fl, jbyteArray payload) {
    (void)cls;
    jsize n = payload ? (*env)->GetArrayLength(env, payload) : 0;
    jbyte *src = (payload && n > 0) ? (*env)->GetByteArrayElements(env, payload, NULL) : NULL;
    int32_t cap = (int32_t)n + 32;
    uint8_t *dst = (uint8_t *)malloc((size_t)cap);
    if (!dst) { if (src) (*env)->ReleaseByteArrayElements(env, payload, src, JNI_ABORT); return NULL; }
    int32_t out_n = he_drive_aa_frame_encode(ch, fl, (uint64_t)(uintptr_t)src, (int32_t)n, (uint64_t)(uintptr_t)dst, cap);
    if (src) (*env)->ReleaseByteArrayElements(env, payload, src, JNI_ABORT);
    if (out_n > cap) out_n = cap;
    jbyteArray res = mk_jbytes(env, dst, out_n);
    free(dst);
    return res;
}
JNIEXPORT jlong JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAaFrameDecodeHdr(JNIEnv *env, jclass cls, jbyteArray data) {
    (void)cls;
    if (!data) return -1LL;
    jsize n = (*env)->GetArrayLength(env, data);
    jbyte *src = (*env)->GetByteArrayElements(env, data, NULL);
    if (!src) return -1LL;
    int64_t r = he_drive_aa_frame_decode_hdr((uint64_t)(uintptr_t)src, (int32_t)n);
    (*env)->ReleaseByteArrayElements(env, data, src, JNI_ABORT);
    return (jlong)r;
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAaTouchEncode(JNIEnv *env, jclass cls, jint act, jfloat x, jfloat y, jint ptrId) {
    (void)cls;
    uint8_t dst[32];
    int32_t n = he_drive_aa_touch_encode(act, x, y, ptrId, (uint64_t)(uintptr_t)dst, (int32_t)sizeof(dst));
    if (n > (int32_t)sizeof(dst)) n = (int32_t)sizeof(dst);
    return mk_jbytes(env, dst, n);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAapFrameFlags(JNIEnv *env, jclass cls, jint bulk, jint enc, jint ctrl) {
    (void)env; (void)cls;
    return he_drive_aap_frame_flags(bulk, enc, ctrl);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAapCappedVersion(JNIEnv *env, jclass cls, jint major, jint minor) {
    (void)env; (void)cls;
    return he_drive_aap_capped_version(major, minor);
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAapEncodeMsg(JNIEnv *env, jclass cls, jint ch, jint fl, jint msgId, jbyteArray body) {
    (void)cls;
    jsize n = body ? (*env)->GetArrayLength(env, body) : 0;
    jbyte *src = (body && n > 0) ? (*env)->GetByteArrayElements(env, body, NULL) : NULL;
    int32_t cap = (int32_t)n + 32;
    uint8_t *dst = (uint8_t *)malloc((size_t)cap);
    if (!dst) { if (src) (*env)->ReleaseByteArrayElements(env, body, src, JNI_ABORT); return NULL; }
    int32_t out_n = he_drive_aap_encode_msg(ch, fl, msgId, (uint64_t)(uintptr_t)src, (int32_t)n, (uint64_t)(uintptr_t)dst, cap);
    if (src) (*env)->ReleaseByteArrayElements(env, body, src, JNI_ABORT);
    if (out_n > cap) out_n = cap;
    jbyteArray res = mk_jbytes(env, dst, out_n);
    free(dst);
    return res;
}
JNIEXPORT jlong JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAapParseHdr(JNIEnv *env, jclass cls, jbyteArray data, jint offset) {
    (void)cls;
    if (!data) return -1LL;
    jsize n = (*env)->GetArrayLength(env, data);
    jbyte *src = (*env)->GetByteArrayElements(env, data, NULL);
    if (!src) return -1LL;
    int64_t r = he_drive_aap_parse_hdr((uint64_t)(uintptr_t)src, (int32_t)n, offset);
    (*env)->ReleaseByteArrayElements(env, data, src, JNI_ABORT);
    return (jlong)r;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAapMapTouchAction(JNIEnv *env, jclass cls, jint act) {
    (void)env; (void)cls;
    return he_drive_aap_map_touch_action(act);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAapParseMediaAck(JNIEnv *env, jclass cls, jbyteArray body) {
    (void)cls;
    if (!body) return 1;
    jsize n = (*env)->GetArrayLength(env, body);
    jbyte *src = (*env)->GetByteArrayElements(env, body, NULL);
    if (!src) return 1;
    int32_t r = he_drive_aap_parse_media_ack((uint64_t)(uintptr_t)src, (int32_t)n);
    (*env)->ReleaseByteArrayElements(env, body, src, JNI_ABORT);
    return r;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAapParseFirstVarint1(JNIEnv *env, jclass cls, jbyteArray body) {
    (void)cls;
    if (!body) return -1;
    jsize n = (*env)->GetArrayLength(env, body);
    jbyte *src = (*env)->GetByteArrayElements(env, body, NULL);
    if (!src) return -1;
    int32_t r = he_drive_aap_parse_first_varint1((uint64_t)(uintptr_t)src, (int32_t)n);
    (*env)->ReleaseByteArrayElements(env, body, src, JNI_ABORT);
    return r;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAapSelectVideoCfg(JNIEnv *env, jclass cls, jintArray ws, jintArray hs, jintArray fps) {
    (void)cls;
    if (!ws || !hs || !fps) return 0;
    jsize n1 = (*env)->GetArrayLength(env, ws);
    jsize n2 = (*env)->GetArrayLength(env, hs);
    jsize n3 = (*env)->GetArrayLength(env, fps);
    jsize n = n1 < n2 ? n1 : n2;
    if (n3 < n) n = n3;
    if (n <= 0) return 0;
    jint *p1 = (*env)->GetIntArrayElements(env, ws, NULL);
    jint *p2 = (*env)->GetIntArrayElements(env, hs, NULL);
    jint *p3 = (*env)->GetIntArrayElements(env, fps, NULL);
    int32_t r = (p1 && p2 && p3) ? he_drive_aap_select_video_cfg((uint64_t)(uintptr_t)p1, (uint64_t)(uintptr_t)p2, (uint64_t)(uintptr_t)p3, (int32_t)n) : 0;
    if (p1) (*env)->ReleaseIntArrayElements(env, ws, p1, JNI_ABORT);
    if (p2) (*env)->ReleaseIntArrayElements(env, hs, p2, JNI_ABORT);
    if (p3) (*env)->ReleaseIntArrayElements(env, fps, p3, JNI_ABORT);
    return r;
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAapBuildChannelOpen(JNIEnv *env, jclass cls, jint chId, jint prio) {
    (void)cls;
    uint8_t dst[64];
    int32_t n = he_drive_aap_build_channel_open(chId, prio, (uint64_t)(uintptr_t)dst, (int32_t)sizeof(dst));
    if (n > (int32_t)sizeof(dst)) n = (int32_t)sizeof(dst);
    return mk_jbytes(env, dst, n);
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAapBuildSensorStart(JNIEnv *env, jclass cls, jint st, jint periodMs) {
    (void)cls;
    uint8_t dst[64];
    int32_t n = he_drive_aap_build_sensor_start(st, periodMs, (uint64_t)(uintptr_t)dst, (int32_t)sizeof(dst));
    if (n > (int32_t)sizeof(dst)) n = (int32_t)sizeof(dst);
    return mk_jbytes(env, dst, n);
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAapBuildBtPairing(JNIEnv *env, jclass cls, jint status, jint paired) {
    (void)cls;
    uint8_t dst[64];
    int32_t n = he_drive_aap_build_bt_pairing(status, paired, (uint64_t)(uintptr_t)dst, (int32_t)sizeof(dst));
    if (n > (int32_t)sizeof(dst)) n = (int32_t)sizeof(dst);
    return mk_jbytes(env, dst, n);
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeWaaEncodeFrame(JNIEnv *env, jclass cls, jint msgId, jbyteArray payload) {
    (void)cls;
    jsize n = payload ? (*env)->GetArrayLength(env, payload) : 0;
    jbyte *src = (payload && n > 0) ? (*env)->GetByteArrayElements(env, payload, NULL) : NULL;
    int32_t cap = (int32_t)n + 16;
    uint8_t *dst = (uint8_t *)malloc((size_t)cap);
    if (!dst) { if (src) (*env)->ReleaseByteArrayElements(env, payload, src, JNI_ABORT); return NULL; }
    int32_t out_n = he_drive_waa_encode_frame(msgId, (uint64_t)(uintptr_t)src, (int32_t)n, (uint64_t)(uintptr_t)dst, cap);
    if (src) (*env)->ReleaseByteArrayElements(env, payload, src, JNI_ABORT);
    if (out_n > cap) out_n = cap;
    jbyteArray res = mk_jbytes(env, dst, out_n);
    free(dst);
    return res;
}
JNIEXPORT jlong JNICALL Java_com_amni_drive_helium_HeliumCore_nativeWaaDecodeHdr(JNIEnv *env, jclass cls, jbyteArray data) {
    (void)cls;
    if (!data) return -1LL;
    jsize n = (*env)->GetArrayLength(env, data);
    jbyte *src = (*env)->GetByteArrayElements(env, data, NULL);
    if (!src) return -1LL;
    int64_t r = he_drive_waa_decode_hdr((uint64_t)(uintptr_t)src, (int32_t)n);
    (*env)->ReleaseByteArrayElements(env, data, src, JNI_ABORT);
    return (jlong)r;
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeLinkEncodeFrame(JNIEnv *env, jclass cls, jint msgType, jbyteArray payload) {
    (void)cls;
    jsize n = payload ? (*env)->GetArrayLength(env, payload) : 0;
    jbyte *src = (payload && n > 0) ? (*env)->GetByteArrayElements(env, payload, NULL) : NULL;
    int32_t cap = (int32_t)n + 32;
    uint8_t *dst = (uint8_t *)malloc((size_t)cap);
    if (!dst) { if (src) (*env)->ReleaseByteArrayElements(env, payload, src, JNI_ABORT); return NULL; }
    int32_t out_n = he_drive_link_encode_frame(msgType, (uint64_t)(uintptr_t)src, (int32_t)n, (uint64_t)(uintptr_t)dst, cap);
    if (src) (*env)->ReleaseByteArrayElements(env, payload, src, JNI_ABORT);
    if (out_n > cap) out_n = cap;
    jbyteArray res = mk_jbytes(env, dst, out_n);
    free(dst);
    return res;
}
JNIEXPORT jlong JNICALL Java_com_amni_drive_helium_HeliumCore_nativeLinkDecodeHdr(JNIEnv *env, jclass cls, jbyteArray data) {
    (void)cls;
    if (!data) return -1LL;
    jsize n = (*env)->GetArrayLength(env, data);
    jbyte *src = (*env)->GetByteArrayElements(env, data, NULL);
    if (!src) return -1LL;
    int64_t r = he_drive_link_decode_hdr((uint64_t)(uintptr_t)src, (int32_t)n);
    (*env)->ReleaseByteArrayElements(env, data, src, JNI_ABORT);
    return (jlong)r;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAaSessionNextState(JNIEnv *env, jclass cls, jint cur, jint ev) {
    (void)env; (void)cls;
    return he_drive_aa_session_next_state(cur, ev);
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeTurnPhrase(JNIEnv *env, jclass cls, jbyteArray st, jbyteArray mod, jbyteArray road) {
    (void)cls;
    jsize n1 = st ? (*env)->GetArrayLength(env, st) : 0;
    jsize n2 = mod ? (*env)->GetArrayLength(env, mod) : 0;
    jsize n3 = road ? (*env)->GetArrayLength(env, road) : 0;
    jbyte *p1 = (st && n1 > 0) ? (*env)->GetByteArrayElements(env, st, NULL) : NULL;
    jbyte *p2 = (mod && n2 > 0) ? (*env)->GetByteArrayElements(env, mod, NULL) : NULL;
    jbyte *p3 = (road && n3 > 0) ? (*env)->GetByteArrayElements(env, road, NULL) : NULL;
    int32_t cap = (int32_t)(n1 + n2 + n3) + 128;
    uint8_t *dst = (uint8_t *)malloc((size_t)cap);
    int32_t out_n = dst ? he_drive_turn_phrase((uint64_t)(uintptr_t)p1, (int32_t)n1, (uint64_t)(uintptr_t)p2, (int32_t)n2, (uint64_t)(uintptr_t)p3, (int32_t)n3, (uint64_t)(uintptr_t)dst, cap) : 0;
    if (p1) (*env)->ReleaseByteArrayElements(env, st, p1, JNI_ABORT);
    if (p2) (*env)->ReleaseByteArrayElements(env, mod, p2, JNI_ABORT);
    if (p3) (*env)->ReleaseByteArrayElements(env, road, p3, JNI_ABORT);
    if (!dst) return NULL;
    if (out_n > cap) out_n = cap;
    jbyteArray res = mk_jbytes(env, dst, out_n);
    free(dst);
    return res;
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeDistText(JNIEnv *env, jclass cls, jdouble meters) {
    (void)cls;
    uint8_t dst[64];
    int32_t n = he_drive_dist_text(meters, (uint64_t)(uintptr_t)dst, (int32_t)sizeof(dst));
    if (n > (int32_t)sizeof(dst)) n = (int32_t)sizeof(dst);
    return mk_jbytes(env, dst, n);
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeDistSpoken(JNIEnv *env, jclass cls, jdouble meters) {
    (void)cls;
    uint8_t dst[64];
    int32_t n = he_drive_dist_spoken(meters, (uint64_t)(uintptr_t)dst, (int32_t)sizeof(dst));
    if (n > (int32_t)sizeof(dst)) n = (int32_t)sizeof(dst);
    return mk_jbytes(env, dst, n);
}
JNIEXPORT jdouble JNICALL Java_com_amni_drive_helium_HeliumCore_nativePolylineDistM(JNIEnv *env, jclass cls, jintArray coords, jint pointCount, jdouble lat, jdouble lon) {
    (void)cls;
    if (!coords || pointCount <= 0) return 1e18;
    jsize n = (*env)->GetArrayLength(env, coords);
    if (n < pointCount * 2) return 1e18;
    jint *ptr = (*env)->GetIntArrayElements(env, coords, NULL);
    if (!ptr) return 1e18;
    double r = he_drive_polyline_dist_m((uint64_t)(uintptr_t)ptr, pointCount, lat, lon);
    (*env)->ReleaseIntArrayElements(env, coords, ptr, JNI_ABORT);
    return r;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeIsDrmStreamingPkg(JNIEnv *env, jclass cls, jbyteArray pkg) {
    (void)cls;
    if (!pkg) return 0;
    jsize n = (*env)->GetArrayLength(env, pkg);
    jbyte *p = (*env)->GetByteArrayElements(env, pkg, NULL);
    if (!p) return 0;
    int32_t r = he_drive_is_drm_streaming_pkg((uint64_t)(uintptr_t)p, (int32_t)n);
    (*env)->ReleaseByteArrayElements(env, pkg, p, JNI_ABORT);
    return r;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeWebAppIdForPkg(JNIEnv *env, jclass cls, jbyteArray pkg) {
    (void)cls;
    if (!pkg) return -1;
    jsize n = (*env)->GetArrayLength(env, pkg);
    jbyte *p = (*env)->GetByteArrayElements(env, pkg, NULL);
    if (!p) return -1;
    int32_t r = he_drive_web_app_id_for_pkg((uint64_t)(uintptr_t)p, (int32_t)n);
    (*env)->ReleaseByteArrayElements(env, pkg, p, JNI_ABORT);
    return r;
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeCleanChromeUa(JNIEnv *env, jclass cls, jbyteArray raw) {
    (void)cls;
    if (!raw) return NULL;
    jsize n = (*env)->GetArrayLength(env, raw);
    jbyte *src = (*env)->GetByteArrayElements(env, raw, NULL);
    if (!src) return NULL;
    int32_t cap = (int32_t)n + 64;
    uint8_t *dst = (uint8_t *)malloc((size_t)cap);
    if (!dst) { (*env)->ReleaseByteArrayElements(env, raw, src, JNI_ABORT); return NULL; }
    int32_t out_n = he_drive_clean_chrome_ua((uint64_t)(uintptr_t)src, (int32_t)n, (uint64_t)(uintptr_t)dst, cap);
    (*env)->ReleaseByteArrayElements(env, raw, src, JNI_ABORT);
    if (out_n > cap) out_n = cap;
    jbyteArray res = mk_jbytes(env, dst, out_n);
    free(dst);
    return res;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeSettingsQueryMatch(JNIEnv *env, jclass cls, jbyteArray query, jbyteArray hay) {
    (void)cls;
    jsize n1 = query ? (*env)->GetArrayLength(env, query) : 0;
    jsize n2 = hay ? (*env)->GetArrayLength(env, hay) : 0;
    jbyte *p1 = (query && n1 > 0) ? (*env)->GetByteArrayElements(env, query, NULL) : NULL;
    jbyte *p2 = (hay && n2 > 0) ? (*env)->GetByteArrayElements(env, hay, NULL) : NULL;
    int32_t r = he_drive_settings_query_match((uint64_t)(uintptr_t)p1, (int32_t)n1, (uint64_t)(uintptr_t)p2, (int32_t)n2);
    if (p1) (*env)->ReleaseByteArrayElements(env, query, p1, JNI_ABORT);
    if (p2) (*env)->ReleaseByteArrayElements(env, hay, p2, JNI_ABORT);
    return r;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiRenderInset(JNIEnv *env, jclass cls, jobject directBuf, jint w, jint h, jint top, jint bottom) {
    (void)cls;
    void *ptr = (*env)->GetDirectBufferAddress(env, directBuf);
    jlong cap = (*env)->GetDirectBufferCapacity(env, directBuf);
    if (!ptr || w <= 0 || h <= 0 || cap < (jlong)w * (jlong)h * 4LL) return 0;
    return he_drive_ui_render_inset((uint64_t)(uintptr_t)ptr, w, h, top, bottom);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiSetArt(JNIEnv *env, jclass cls, jobject directBuf, jint w, jint h) {
    (void)cls;
    void *ptr = directBuf ? (*env)->GetDirectBufferAddress(env, directBuf) : NULL;
    jlong cap = directBuf ? (*env)->GetDirectBufferCapacity(env, directBuf) : 0;
    if (!ptr || w <= 0 || h <= 0 || cap < (jlong)w * (jlong)h * 4LL) return he_drive_ui_set_art(0, 0, 0);
    return he_drive_ui_set_art((uint64_t)(uintptr_t)ptr, w, h);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeMediaKeyAction(JNIEnv *env, jclass cls, jint keycode) {
    (void)env; (void)cls;
    return he_drive_media_key_action(keycode);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAutoPlayDecide(JNIEnv *env, jclass cls, jint enabled, jint hasPkg, jint playing, jint sinceS) {
    (void)env; (void)cls;
    return he_drive_auto_play_decide(enabled, hasPkg, playing, sinceS);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeMediaPick(JNIEnv *env, jclass cls, jint chosen, jint count, jint playingMask) {
    (void)env; (void)cls;
    return he_drive_media_pick(chosen, count, playingMask);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeMediaResolve(JNIEnv *env, jclass cls, jint action, jint playing) {
    (void)env; (void)cls;
    return he_drive_media_resolve(action, playing);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeDisconnectPause(JNIEnv *env, jclass cls, jint kind, jint majorClass) {
    (void)env; (void)cls;
    return he_drive_disconnect_pause(kind, majorClass);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiSelect(JNIEnv *env, jclass cls, jint slot) {
    (void)env; (void)cls;
    return he_drive_ui_select(slot);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeUiOpenTutorial(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    return he_drive_ui_open_tutorial();
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAdbIsLocalIp(JNIEnv *env, jclass cls, jbyteArray cand, jbyteArray csv) {
    (void)cls;
    jsize n1 = cand ? (*env)->GetArrayLength(env, cand) : 0;
    jsize n2 = csv ? (*env)->GetArrayLength(env, csv) : 0;
    jbyte *p1 = (cand && n1 > 0) ? (*env)->GetByteArrayElements(env, cand, NULL) : NULL;
    jbyte *p2 = (csv && n2 > 0) ? (*env)->GetByteArrayElements(env, csv, NULL) : NULL;
    int32_t r = he_drive_adb_is_local_ip((uint64_t)(uintptr_t)p1, (int32_t)n1, (uint64_t)(uintptr_t)p2, (int32_t)n2);
    if (p1) (*env)->ReleaseByteArrayElements(env, cand, p1, JNI_ABORT);
    if (p2) (*env)->ReleaseByteArrayElements(env, csv, p2, JNI_ABORT);
    return r;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAdbPickPort(JNIEnv *env, jclass cls, jint tlsPort, jint tcpPort, jint savedPort) {
    (void)env; (void)cls;
    return he_drive_adb_pick_port(tlsPort, tcpPort, savedPort);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeMediaPlayFallback(JNIEnv *env, jclass cls, jint bridged, jint hasPreferred, jint hasInstalled) {
    (void)env; (void)cls;
    return he_drive_media_play_fallback(bridged, hasPreferred, hasInstalled);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeTileOpenDecide(JNIEnv *env, jclass cls, jint isMap, jint isDrm, jint hasWeb, jint isAudio, jint engineReady, jint carMode) {
    (void)env; (void)cls;
    return he_drive_tile_open_decide(isMap, isDrm, hasWeb, isAudio, engineReady, carMode);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeVoiceIntentKind(JNIEnv *env, jclass cls, jbyteArray raw) {
    (void)cls;
    if (!raw) return 0;
    jsize n = (*env)->GetArrayLength(env, raw);
    if (n <= 0) return 0;
    jbyte *p = (*env)->GetByteArrayElements(env, raw, NULL);
    if (!p) return 0;
    int32_t r = he_drive_voice_intent_kind((uint64_t)(uintptr_t)p, (int32_t)n);
    (*env)->ReleaseByteArrayElements(env, raw, p, JNI_ABORT);
    return r;
}
JNIEXPORT jbyteArray JNICALL Java_com_amni_drive_helium_HeliumCore_nativeVoiceIntentQuery(JNIEnv *env, jclass cls, jbyteArray raw) {
    (void)cls;
    if (!raw) return NULL;
    jsize n = (*env)->GetArrayLength(env, raw);
    if (n <= 0) return mk_jbytes(env, NULL, 0);
    jbyte *p = (*env)->GetByteArrayElements(env, raw, NULL);
    if (!p) return NULL;
    int32_t cap = (int32_t)n + 16;
    uint8_t *dst = (uint8_t *)malloc((size_t)cap);
    if (!dst) { (*env)->ReleaseByteArrayElements(env, raw, p, JNI_ABORT); return NULL; }
    int32_t out_n = he_drive_voice_intent_query((uint64_t)(uintptr_t)p, (int32_t)n, (uint64_t)(uintptr_t)dst, cap);
    (*env)->ReleaseByteArrayElements(env, raw, p, JNI_ABORT);
    if (out_n > cap) out_n = cap;
    jbyteArray res = mk_jbytes(env, dst, out_n);
    free(dst);
    return res;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeOtaBannerState(JNIEnv *env, jclass cls, jint downloading, jint hasPending, jint hasNotice, jint actionable) {
    (void)env; (void)cls;
    return he_drive_ota_banner_state(downloading, hasPending, hasNotice, actionable);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAapShouldOpenAudioSink(JNIEnv *env, jclass cls, jint usbAudioArmed) {
    (void)env; (void)cls;
    return he_drive_aap_should_open_audio_sink(usbAudioArmed);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAapAudioFocusReply(JNIEnv *env, jclass cls, jint usbAudioArmed, jint requestedFocus) {
    (void)env; (void)cls;
    return he_drive_aap_audio_focus_reply(usbAudioArmed, requestedFocus);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeIsSystemNonMediaPkg(JNIEnv *env, jclass cls, jbyteArray pkg) {
    (void)cls;
    if (!pkg) return 1;
    jsize n = (*env)->GetArrayLength(env, pkg);
    if (n <= 0) return 1;
    jbyte *p = (*env)->GetByteArrayElements(env, pkg, NULL);
    if (!p) return 1;
    int32_t r = he_drive_is_system_non_media_pkg((uint64_t)(uintptr_t)p, (int32_t)n);
    (*env)->ReleaseByteArrayElements(env, pkg, p, JNI_ABORT);
    return r;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeBtAudioConnected(JNIEnv *env, jclass cls, jintArray outputTypes, jint profileMask, jint legacyFlags) {
    (void)cls;
    if (!outputTypes) return he_drive_bt_audio_connected(0, 0, profileMask, legacyFlags);
    jsize n = (*env)->GetArrayLength(env, outputTypes);
    if (n <= 0) return he_drive_bt_audio_connected(0, 0, profileMask, legacyFlags);
    jint *ptr = (*env)->GetIntArrayElements(env, outputTypes, NULL);
    if (!ptr) return he_drive_bt_audio_connected(0, 0, profileMask, legacyFlags);
    int32_t r = he_drive_bt_audio_connected((uint64_t)(uintptr_t)ptr, (int32_t)n, profileMask, legacyFlags);
    (*env)->ReleaseIntArrayElements(env, outputTypes, ptr, JNI_ABORT);
    return r;
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeDisconnectPauseBt(JNIEnv *env, jclass cls, jint kind, jint majorClass, jint btAudioActive, jint usbAudioStreaming) {
    (void)env; (void)cls;
    return he_drive_disconnect_pause_bt(kind, majorClass, btAudioActive, usbAudioStreaming);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeVirtualDisplayFlagTier(JNIEnv *env, jclass cls, jint sdk, jint tier) {
    (void)env; (void)cls;
    return he_drive_virtual_display_flag_tier(sdk, tier);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAngelVersionUsable(JNIEnv *env, jclass cls, jint version, jint minCompat) {
    (void)env; (void)cls;
    return he_drive_angel_version_usable(version, minCompat);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeEmbedMaskForSlots(JNIEnv *env, jclass cls, jint mapReady, jint mediaReady) {
    (void)env; (void)cls;
    return he_drive_embed_mask_for_slots(mapReady, mediaReady);
}
JNIEXPORT jfloat JNICALL Java_com_amni_drive_helium_HeliumCore_nativeClampTouchCoord(JNIEnv *env, jclass cls, jfloat pos, jfloat origin, jfloat span, jint targetPx) {
    (void)env; (void)cls;
    return he_drive_clamp_touch_coord(pos, origin, span, targetPx);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAdbWifiAvailable(JNIEnv *env, jclass cls, jint hasWifiAnyNet, jint activeWifi, jint wifiMgrOn) {
    (void)env; (void)cls;
    return he_drive_adb_wifi_available(hasWifiAnyNet, activeWifi, wifiMgrOn);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAdbShouldUpgradeAngel(JNIEnv *env, jclass cls, jint curVer, jint targetVer, jint minCompat, jint hasWifi, jint wirelessOn, jint tcp5555) {
    (void)env; (void)cls;
    return he_drive_adb_should_upgrade_angel(curVer, targetVer, minCompat, hasWifi, wirelessOn, tcp5555);
}
JNIEXPORT jint JNICALL Java_com_amni_drive_helium_HeliumCore_nativeAdbExtractPort(JNIEnv *env, jclass cls, jbyteArray raw) {
    (void)cls;
    if (!raw) return -1;
    jsize n = (*env)->GetArrayLength(env, raw);
    if (n <= 0) return -1;
    jbyte *p = (*env)->GetByteArrayElements(env, raw, NULL);
    if (!p) return -1;
    int32_t r = he_drive_adb_extract_port((uint64_t)(uintptr_t)p, (int32_t)n);
    (*env)->ReleaseByteArrayElements(env, raw, p, JNI_ABORT);
    return r;
}
