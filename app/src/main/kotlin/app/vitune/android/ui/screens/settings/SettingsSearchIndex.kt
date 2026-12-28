package app.vitune.android.ui.screens.settings

import androidx.annotation.StringRes
import app.vitune.android.R

/**
 * One setting that can be found by the settings search: localized or raw title, description,
 * section heading, optional search keywords, and target tab index.
 */
internal class IndexedSetting(
    @StringRes val title: Int? = null,
    @StringRes val text: Int? = null,
    @StringRes val group: Int? = null,
    val tab: Int,
    val rawTitle: String? = null,
    val rawText: String? = null,
    val rawGroup: String? = null,
    val keywords: String = ""
) {
    constructor(
        @StringRes title: Int,
        @StringRes text: Int?,
        @StringRes group: Int?,
        tab: Int,
        keywords: String = ""
    ) : this(
        title = title,
        text = text,
        group = group,
        tab = tab,
        rawTitle = null,
        rawText = null,
        rawGroup = null,
        keywords = keywords
    )
}

private fun rawSetting(
    title: String,
    text: String? = null,
    group: String? = null,
    @StringRes groupRes: Int? = null,
    tab: Int,
    keywords: String = ""
) = IndexedSetting(
    title = null,
    text = null,
    group = groupRes,
    tab = tab,
    rawTitle = title,
    rawText = text,
    rawGroup = group,
    keywords = keywords
)

/**
 * Index of the settings shown on the category pages, so the search can find
 * every setting, not just the ones that can be toggled straight from the results.
 */
internal val SettingsSearchIndex: List<IndexedSetting> = listOf(
    // 0: Appearance
    IndexedSetting(R.string.theme_style, null, R.string.theme, 0, "expressive classic material 3"),
    IndexedSetting(R.string.customize_expressive_elements, R.string.customize_expressive_elements_desc, R.string.theme, 0, "expressive classic buttons cards rail"),
    IndexedSetting(R.string.expressive_nav_rail, R.string.expressive_nav_rail_desc, R.string.theme, 0, "expressive pill rail navigation"),
    IndexedSetting(R.string.expressive_color_palette, R.string.expressive_color_palette_desc, R.string.theme, 0, "material you tonal palette expressive classic"),
    IndexedSetting(R.string.expressive_card_backgrounds, R.string.expressive_card_backgrounds_desc, R.string.theme, 0, "rounded cards dialogs menus buttons classic"),
    IndexedSetting(R.string.expressive_bottom_bar, R.string.expressive_bottom_bar_desc, R.string.theme, 0, "pill connected button group classic bottom bar"),
    IndexedSetting(R.string.expressive_mini_player_buttons, R.string.expressive_mini_player_buttons_desc, R.string.theme, 0, "classic borderless no background miniplayer buttons"),
    IndexedSetting(R.string.drawer_mode, R.string.drawer_mode_desc, R.string.navigation, 0, "sidebar menu drawer rail"),
    IndexedSetting(R.string.drawer_close_after_change, R.string.drawer_close_after_change_desc, R.string.navigation, 0, "auto close drawer sidebar switch tab"),
    IndexedSetting(R.string.nav_rail_on_right, R.string.nav_rail_on_right_desc, R.string.navigation, 0, "drawer on right sidebar edge"),
    rawSetting(
        title = "Navigation alignment",
        text = "Align the navigation tabs inside the rail or drawer",
        groupRes = R.string.navigation,
        tab = 0,
        keywords = "nav rail drawer tabs left center right alignment"
    ),
    rawSetting(
        title = "Navigation vertical alignment",
        text = "Position the navigation tabs vertically inside the rail or drawer",
        groupRes = R.string.navigation,
        tab = 0,
        keywords = "nav rail drawer tabs top center bottom vertical alignment"
    ),
    rawSetting(
        title = "Menu buttons at bottom",
        text = "Move the Settings and quick toggle buttons from the top of the home menu to the bottom",
        groupRes = R.string.navigation,
        tab = 0,
        keywords = "settings quick toggle buttons bottom top home menu drawer"
    ),
    rawSetting(
        title = "Buttons follow tab alignment",
        text = "Align the drawer menu buttons to match the navigation tabs",
        groupRes = R.string.navigation,
        tab = 0,
        keywords = "drawer landscape buttons align tabs"
    ),
    rawSetting(
        title = "Menu buttons alignment",
        text = "Align the drawer menu buttons independently from the navigation tabs",
        groupRes = R.string.navigation,
        tab = 0,
        keywords = "drawer menu buttons left center right align"
    ),
    IndexedSetting(R.string.back_to_quick_picks, R.string.back_to_quick_picks_desc, R.string.navigation, 0, "back gesture first tab quick picks home"),
    rawSetting(
        title = "Page title size",
        text = "Adjust the size of the header title across all pages",
        group = "Header",
        tab = 0,
        keywords = "header title scale font size bigger smaller"
    ),
    rawSetting(
        title = "Page title alignment",
        text = "Align page header titles to left, center, or right",
        group = "Header",
        tab = 0,
        keywords = "header title alignment position"
    ),
    rawSetting(
        title = "Quick Picks title",
        text = "Choose or customize the title displayed on the Quick Picks page",
        group = "Header",
        tab = 0,
        keywords = "custom greeting header quick picks name"
    ),
    rawSetting(
        title = "Edit custom title",
        text = "Set a custom template for the Quick Picks page header",
        group = "Header",
        tab = 0,
        keywords = "quick picks custom title template header"
    ),
    IndexedSetting(R.string.use_material_symbols, R.string.use_material_symbols_desc, R.string.theme, 0, "icons filled symbols"),
    IndexedSetting(R.string.lyrics_optimized_android_12, R.string.lyrics_optimized_android_12_description, R.string.theme, 0, "live blur cpu gpu static android 12 performance"),
    IndexedSetting(R.string.color_source, null, R.string.colors, 0, "dynamic wallpaper album accent"),
    rawSetting(
        title = "Color style",
        text = "Choose the Material You dynamic palette style",
        groupRes = R.string.colors,
        tab = 0,
        keywords = "material you dynamic scheme tonal spot vibrant expressive monochrome"
    ),
    IndexedSetting(R.string.color_mode, null, R.string.colors, 0, "dark light system theme"),
    IndexedSetting(R.string.darkness, null, R.string.colors, 0, "amoled pure black pitch dark oled"),
    IndexedSetting(R.string.thumbnail_roundness, null, R.string.shapes, 0, "cover artwork corner radius rounded"),
    IndexedSetting(R.string.language, null, R.string.text, 0, "locale lang"),
    IndexedSetting(R.string.font, null, R.string.text, 0, "typeface text"),
    IndexedSetting(R.string.use_system_font, R.string.use_system_font_description, R.string.text, 0),
    IndexedSetting(R.string.apply_font_padding, R.string.apply_font_padding_description, R.string.text, 0),
    rawSetting(
        title = "Film grain overlay",
        text = "Render a subtle tileable grain texture over the entire app",
        group = "Grain overlay",
        tab = 0,
        keywords = "noise texture retro film overlay"
    ),
    rawSetting(
        title = "Grain intensity",
        text = "Controls how strong the grain appears",
        group = "Grain overlay",
        tab = 0,
        keywords = "film noise opacity strength"
    ),
    rawSetting(
        title = "Grain size",
        text = "Adjusts the size of each grain speck",
        group = "Grain overlay",
        tab = 0,
        keywords = "film noise scale speck"
    ),
    rawSetting(
        title = "Grain density",
        text = "Balances sparse dust against dense film grain",
        group = "Grain overlay",
        tab = 0,
        keywords = "film noise dust dense"
    ),
    rawSetting(
        title = "Monochrome grain",
        text = "Use classic black-and-white grain instead of color noise",
        group = "Grain overlay",
        tab = 0,
        keywords = "black white film noise"
    ),
    rawSetting(
        title = "Grain blend mode",
        text = "Choose how the grain overlay blends with the app",
        group = "Grain overlay",
        tab = 0,
        keywords = "film noise overlay soft light"
    ),
    rawSetting(
        title = "Animate grain",
        text = "Shift the grain pattern continuously like moving film",
        group = "Grain overlay",
        tab = 0,
        keywords = "moving film noise animation"
    ),
    rawSetting(
        title = "Grain animation speed",
        text = "Higher FPS looks smoother; lower FPS feels cinematic and saves battery",
        group = "Grain overlay",
        tab = 0,
        keywords = "film noise fps speed battery"
    ),
    rawSetting(
        title = "Tooltips",
        text = "Show labels on long-press and hover for icon buttons",
        group = "Accessibility",
        tab = 0,
        keywords = "tooltip tooltips accessibility hint hints label labels hover long press popup"
    ),
    IndexedSetting(R.string.app_icon, null, R.string.app_icon, 0, "logo launcher"),
    IndexedSetting(R.string.show_song_cover, R.string.show_song_cover_description, R.string.lockscreen, 0, "artwork thumbnail lockscreen"),

    // 1: Player
    IndexedSetting(R.string.player_layout, null, R.string.layout_and_controls, 1, "classic modern expressive"),
    IndexedSetting(R.string.show_like_button, R.string.show_like_button_description, R.string.layout_and_controls, 1, "heart favorite"),
    IndexedSetting(R.string.seek_bar_style, null, R.string.layout_and_controls, 1, "wavy squiggly tapered wave static progress"),
    rawSetting(
        title = "Seekbar thickness",
        text = "Adjust the thickness of the playback progress bar",
        groupRes = R.string.layout_and_controls,
        tab = 1,
        keywords = "seek bar scrubber progress width height dp"
    ),
    IndexedSetting(R.string.seek_bar_quality, null, R.string.layout_and_controls, 1, "wavy seek bar quality smooth fps"),
    IndexedSetting(R.string.tapered_wave_frequency, null, R.string.layout_and_controls, 1),
    IndexedSetting(R.string.tapered_wave_length, null, R.string.layout_and_controls, 1),
    IndexedSetting(R.string.show_seekbar_on_top, R.string.show_seekbar_on_top_description, R.string.layout_and_controls, 1),
    IndexedSetting(R.string.player_text_marquee, R.string.player_text_marquee_description, R.string.layout_and_controls, 1, "auto scroll overflowing song title artist marquee"),
    IndexedSetting(R.string.player_bottom_bar_buttons, R.string.player_bottom_bar_buttons_description, R.string.layout_and_controls, 1, "repeat loop lyrics queue canvas share sleep timer reorder customize"),
    IndexedSetting(R.string.player_corner_radius, null, R.string.layout_and_controls, 1, "calibrate screen corner rounded"),
    rawSetting(
        title = "Player top handle",
        text = "Show a subtle handle at the top of the player that closes it when tapped and shifts the cover closer to the title",
        groupRes = R.string.layout_and_controls,
        tab = 1,
        keywords = "top handle pill drag collapse close cover spacing"
    ),
    IndexedSetting(R.string.player_background_style, null, R.string.background, 1, "gradient blur solid mesh"),
    rawSetting(
        title = "Animated artwork",
        text = "Play looping videos behind the player when a source has one",
        groupRes = R.string.animated_artwork,
        tab = 1,
        keywords = "canvas video motion artwork apple music spotify"
    ),
    rawSetting(
        title = "Animated artwork quality",
        text = "Choose video resolution for animated artwork and canvas",
        groupRes = R.string.animated_artwork,
        tab = 1,
        keywords = "canvas resolution quality video"
    ),
    rawSetting(
        title = "Off on mobile data",
        text = "Only load animated artwork on Wi-Fi",
        groupRes = R.string.animated_artwork,
        tab = 1,
        keywords = "canvas wifi cellular mobile data"
    ),
    IndexedSetting(R.string.canvas_style, null, R.string.animated_artwork, 1, "cover wide fullscreen bleed"),
    IndexedSetting(R.string.canvas_style_for_static_covers, R.string.canvas_style_for_static_covers_description, R.string.animated_artwork, 1, "still cover wide fullscreen bleed"),
    rawSetting(
        title = "Live canvas bleed blur",
        text = "Refresh the blurred backdrop from the video while it plays",
        groupRes = R.string.animated_artwork,
        tab = 1,
        keywords = "bleed backdrop video blur live"
    ),
    IndexedSetting(R.string.pause_canvas_with_song, R.string.pause_canvas_with_song_description, R.string.animated_artwork, 1),
    IndexedSetting(R.string.status_bar_gradient_contrast, R.string.status_bar_gradient_contrast_description, R.string.animated_artwork, 1),
    rawSetting(
        title = "Miniplayer transition",
        text = "Choose how the miniplayer expands into the full player",
        groupRes = R.string.miniplayer,
        tab = 1,
        keywords = "reveal slide morph animation expand"
    ),
    rawSetting(
        title = "Blur while revealing",
        text = "The player starts blurred and sharpens as it opens; uses a static player blur when optimised blur is on",
        groupRes = R.string.miniplayer,
        tab = 1,
        keywords = "reveal blur miniplayer open animation"
    ),
    rawSetting(
        title = "Reveal blur strength",
        text = "Adjust how strong the blur is while revealing the player",
        groupRes = R.string.miniplayer,
        tab = 1,
        keywords = "reveal blur radius px strength"
    ),
    rawSetting(
        title = "Floating miniplayer",
        text = "Rounded pill that floats above the navigation; turn off for the classic full-width bar",
        groupRes = R.string.miniplayer,
        tab = 1,
        keywords = "floating pill classic full width mini player"
    ),
    IndexedSetting(R.string.mini_player_corner_radius, R.string.mini_player_corner_radius_description, R.string.miniplayer, 1, "pill rounded radius"),
    rawSetting(
        title = "Adapt to screen corners",
        text = "Match the miniplayer corner radius to your device screen corners automatically",
        groupRes = R.string.miniplayer,
        tab = 1,
        keywords = "miniplayer screen corner radius match auto"
    ),
    rawSetting(
        title = "Miniplayer bounce",
        text = "Settle into the bar with a small bounce",
        groupRes = R.string.miniplayer,
        tab = 1,
        keywords = "miniplayer spring impact bounce animation"
    ),
    rawSetting(
        title = "Bounce intensity",
        text = "Adjust how strong the miniplayer impact bounce feels",
        groupRes = R.string.miniplayer,
        tab = 1,
        keywords = "miniplayer bounce strength intensity"
    ),
    IndexedSetting(R.string.previous_button_while_collapsed, R.string.previous_button_while_collapsed_description, R.string.miniplayer, 1, "prev skip collapsed mini player"),
    IndexedSetting(R.string.swipe_horizontally_to_close, R.string.swipe_horizontally_to_close_description, R.string.miniplayer, 1),
    rawSetting(
        title = "Queue swipe-up indicator",
        text = "Show a handle on the bottom bar that hints at the queue",
        groupRes = R.string.queue,
        tab = 1,
        keywords = "queue pill handle indicator swipe up"
    ),
    IndexedSetting(R.string.swipe_to_remove_item, R.string.swipe_to_remove_item_description, R.string.queue, 1),
    IndexedSetting(R.string.auto_open_player, R.string.auto_open_player_description, R.string.opening_and_animation, 1),
    IndexedSetting(R.string.cover_animations, R.string.cover_animations_description, R.string.opening_and_animation, 1, "morph transition"),
    IndexedSetting(R.string.pip, R.string.pip_description, R.string.opening_and_animation, 1),
    IndexedSetting(R.string.system_bars_apply_in, null, R.string.screen_and_system_bars, 1),
    IndexedSetting(R.string.hide_status_bar, R.string.hide_status_bar_description, R.string.screen_and_system_bars, 1),
    IndexedSetting(R.string.hide_navigation_bar, R.string.hide_navigation_bar_description, R.string.screen_and_system_bars, 1),
    IndexedSetting(R.string.keep_screen_awake, R.string.keep_screen_awake_description, R.string.screen_and_system_bars, 1),

    // 2: Playback
    IndexedSetting(R.string.persistent_queue, R.string.persistent_queue_description, R.string.queue_and_session, 2),
    IndexedSetting(R.string.resume_playback, R.string.resume_playback_description, R.string.queue_and_session, 2, "bluetooth headphones"),
    IndexedSetting(R.string.stop_when_closed, R.string.stop_when_closed_description, R.string.queue_and_session, 2, "recents swipe close"),
    IndexedSetting(R.string.pause_minimum_volume, R.string.pause_minimum_volume_description, R.string.behaviour, 2),
    IndexedSetting(R.string.skip_on_error, R.string.skip_on_error_description, R.string.behaviour, 2),
    IndexedSetting(R.string.sponsor_block, R.string.sponsor_block_description, R.string.behaviour, 2),
    IndexedSetting(R.string.skip_silence, R.string.skip_silence_description, R.string.silence_and_crossfade, 2),
    IndexedSetting(R.string.minimum_silence_length, R.string.minimum_silence_length_description, R.string.silence_and_crossfade, 2),
    IndexedSetting(R.string.crossfade, R.string.crossfade_description, R.string.silence_and_crossfade, 2),
    IndexedSetting(R.string.crossfade_duration, R.string.crossfade_duration_description, R.string.silence_and_crossfade, 2),
    IndexedSetting(R.string.crossfade_gapless, R.string.crossfade_gapless_description, R.string.silence_and_crossfade, 2),
    IndexedSetting(R.string.audio_quality, R.string.audio_quality_description, R.string.audio_and_effects, 2),
    IndexedSetting(R.string.loudness_normalization, R.string.loudness_normalization_description, R.string.audio_and_effects, 2),
    IndexedSetting(R.string.loudness_base_gain, R.string.loudness_base_gain_description, R.string.audio_and_effects, 2),
    IndexedSetting(R.string.bass_boost, R.string.bass_boost_description, R.string.audio_and_effects, 2),
    IndexedSetting(R.string.bass_boost_level, R.string.bass_boost_level_description, R.string.audio_and_effects, 2),
    IndexedSetting(R.string.reverb, null, R.string.audio_and_effects, 2),
    IndexedSetting(R.string.audio_focus, R.string.audio_focus_description, R.string.audio_and_effects, 2),
    IndexedSetting(R.string.equalizer, R.string.equalizer_description, R.string.audio_and_effects, 2, "eq"),

    // 3: Lyrics
    IndexedSetting(R.string.lyrics_animation_style, null, R.string.lyrics_style_and_layout, 3, "metrolyrics accompanist simple"),
    IndexedSetting(R.string.lyrics_location, null, R.string.lyrics_style_and_layout, 3),
    IndexedSetting(R.string.lyrics_text_position, null, R.string.lyrics_style_and_layout, 3),
    IndexedSetting(R.string.lyrics_use_app_font, R.string.lyrics_use_app_font_description, R.string.lyrics_style_and_layout, 3),
    IndexedSetting(R.string.lyrics_line_blur, R.string.lyrics_line_blur_description, R.string.lyrics_effects_and_motion, 3, "inactive live blur"),
    IndexedSetting(R.string.lyrics_shine, R.string.lyrics_shine_description, R.string.lyrics_effects_and_motion, 3),
    IndexedSetting(R.string.lyrics_fade, R.string.lyrics_fade_description, R.string.lyrics_effects_and_motion, 3),
    rawSetting(
        title = "Slide up when opening",
        text = "Smoothly glide the lyrics upward as they fade in",
        groupRes = R.string.lyrics_effects_and_motion,
        tab = 3,
        keywords = "lyrics opening slide up animation transition"
    ),
    IndexedSetting(R.string.lyrics_glow, R.string.lyrics_glow_description, R.string.lyrics_effects_and_motion, 3),
    IndexedSetting(R.string.lyrics_scroll_speed, R.string.lyrics_scroll_speed_description, R.string.lyrics_effects_and_motion, 3),
    IndexedSetting(R.string.hide_lyrics_fullscreen_button, R.string.hide_lyrics_fullscreen_button_description, R.string.lyrics_performance_and_fullscreen, 3),
    IndexedSetting(R.string.dim_bottom_bar_in_fullscreen, R.string.dim_bottom_bar_in_fullscreen_description, R.string.lyrics_performance_and_fullscreen, 3, "fullscreen lyrics bottom menu opacity dim"),
    IndexedSetting(R.string.lyrics_translation, R.string.lyrics_translation_description, R.string.lyrics_translation_and_romanization, 3),
    IndexedSetting(R.string.lyrics_auto_translate, R.string.lyrics_auto_translate_description, R.string.lyrics_translation_and_romanization, 3),
    IndexedSetting(R.string.lyrics_romanization, R.string.lyrics_romanization_description, R.string.lyrics_translation_and_romanization, 3, "romaji"),
    IndexedSetting(R.string.lyrics_romanized_only, R.string.lyrics_romanized_only_description, R.string.lyrics_translation_and_romanization, 3, "japanese romaji hide original"),
    IndexedSetting(R.string.lyrics_player_line, R.string.lyrics_player_line_description, R.string.lyrics_player_line_group, 3, "active line above title"),
    rawSetting(
        title = "Active line style",
        text = "Choose how the active lyric line in the player is rendered",
        groupRes = R.string.lyrics_player_line_group,
        tab = 3,
        keywords = "active line reveal simple style player lyrics"
    ),
    IndexedSetting(R.string.lyrics_line_sync, null, R.string.lyrics_player_line_group, 3, "word line sync active lyric"),
    IndexedSetting(R.string.lyrics_line_alignment, null, R.string.lyrics_player_line_group, 3, "left center right align active lyric"),
    IndexedSetting(R.string.lyrics_mini_player, R.string.lyrics_mini_player_description, R.string.lyrics_player_line_group, 3),
    IndexedSetting(R.string.lyrics_player_line_blur, R.string.lyrics_player_line_blur_description, R.string.lyrics_player_line_group, 3),
    rawSetting(
        title = "Zoom out animation",
        text = "Subtly zoom out the active lyric line while it plays",
        groupRes = R.string.lyrics_player_line_group,
        tab = 3,
        keywords = "active lyric line zoom scale animation"
    ),
    IndexedSetting(R.string.lyrics_bounce, R.string.lyrics_bounce_description, R.string.lyrics_player_line_group, 3, "long word bounce"),
    IndexedSetting(R.string.lyrics_player_line_romanized, R.string.lyrics_player_line_romanized_description, R.string.lyrics_player_line_group, 3, "romaji active line"),
    IndexedSetting(R.string.lyrics_prioritize_word_sync, R.string.lyrics_prioritize_word_sync_description, R.string.lyrics_sources_and_preloading, 3, "word synced accuracy provider priority"),
    IndexedSetting(R.string.lyrics_priority_mode, null, R.string.lyrics_sources_and_preloading, 3, "quality fast custom providers order"),
    IndexedSetting(R.string.lyrics_preload_count, R.string.lyrics_preload_count_description, R.string.lyrics_sources_and_preloading, 3),
    IndexedSetting(R.string.lyrics_preload_at_75, R.string.lyrics_preload_at_75_description, R.string.lyrics_sources_and_preloading, 3),
    IndexedSetting(R.string.lyrics_preload_wifi_only, R.string.lyrics_preload_wifi_only_description, R.string.lyrics_sources_and_preloading, 3),

    // 4: Library & search
    IndexedSetting(R.string.swipe_to_hide_song, R.string.swipe_to_hide_song_description, R.string.songs, 4, "blacklist"),
    IndexedSetting(R.string.swipe_to_hide_song_confirm, R.string.swipe_to_hide_song_confirm_description, R.string.songs, 4, "blacklist confirm"),
    IndexedSetting(R.string.hide_explicit, R.string.hide_explicit_description, R.string.songs, 4, "nsfw explicit e icon"),
    IndexedSetting(R.string.explicit_badge_on_title, R.string.explicit_badge_on_title_description, R.string.songs, 4, "explicit icon badge in front of name before title song artist"),
    IndexedSetting(R.string.search_back_to_home, R.string.search_back_to_home_description, R.string.search, 4),
    IndexedSetting(R.string.open_all_tab_on_search, R.string.open_all_tab_on_search_desc, R.string.search, 4, "all results tab search"),
    IndexedSetting(R.string.auto_sync_playlists, R.string.auto_sync_playlists_description, R.string.playlists, 4),
    IndexedSetting(R.string.top_list_length, R.string.top_list_length_description, R.string.playlists, 4),
    IndexedSetting(R.string.quick_picks_source, null, R.string.quick_picks, 4),
    IndexedSetting(R.string.quick_picks_cache, R.string.quick_picks_cache_description, R.string.quick_picks, 4),
    IndexedSetting(R.string.max_dynamic_thumbnail_size, R.string.max_dynamic_thumbnail_size_description, R.string.dynamic_thumbnails, 4),

    // 5: Storage & backup
    IndexedSetting(R.string.max_size, null, R.string.image_cache, 5),
    IndexedSetting(R.string.pause_song_cache, R.string.pause_song_cache_description, R.string.song_cache, 5),
    IndexedSetting(R.string.pre_cache_artwork, R.string.pre_cache_artwork_description, R.string.song_cache, 5),
    IndexedSetting(R.string.pre_cache_lyrics, R.string.pre_cache_lyrics_description, R.string.song_cache, 5),
    IndexedSetting(R.string.backup, R.string.backup_action_description, R.string.backup_and_restore, 5),
    IndexedSetting(R.string.restore, R.string.restore_description, R.string.backup_and_restore, 5),

    // 6: Privacy
    IndexedSetting(R.string.incognito_mode, R.string.incognito_mode_description, R.string.incognito, 6),
    IndexedSetting(R.string.incognito_quick_toggle, R.string.incognito_quick_toggle_description, R.string.incognito, 6),
    rawSetting(
        title = "Button image (when off)",
        text = "Choose a custom icon or Discord avatar for the incognito quick toggle button",
        groupRes = R.string.incognito,
        tab = 6,
        keywords = "incognito avatar discord custom icon image"
    ),
    IndexedSetting(R.string.incognito_disable_rpc, R.string.incognito_disable_rpc_description, R.string.incognito, 6),
    IndexedSetting(R.string.incognito_monochrome_palette, R.string.incognito_monochrome_palette_description, R.string.incognito, 6),
    IndexedSetting(R.string.pause_playback_history, R.string.pause_playback_history_description, R.string.playback_and_stats, 6),
    IndexedSetting(R.string.reset_quick_picks, null, R.string.playback_and_stats, 6),
    IndexedSetting(R.string.pause_playback_time, R.string.format_pause_playback_time_description, R.string.playback_and_stats, 6),
    IndexedSetting(R.string.reset_blacklist, null, R.string.playback_and_stats, 6),
    IndexedSetting(R.string.report_history, R.string.report_history_description, R.string.playback_and_stats, 6),
    IndexedSetting(R.string.pause_search_history, R.string.pause_search_history_description, R.string.search_history, 6),
    IndexedSetting(R.string.clear_search_history, null, R.string.search_history, 6),

    // 7: Accounts & sync
    IndexedSetting(R.string.use_login_for_browse, R.string.use_login_for_browse_description, R.string.youtube_account, 7),
    IndexedSetting(R.string.instance, null, R.string.piped, 7),
    IndexedSetting(R.string.custom_instance, null, R.string.piped, 7),
    IndexedSetting(R.string.add_account, R.string.add_account_description, R.string.piped, 7),
    IndexedSetting(R.string.learn_more, R.string.learn_more_description, R.string.piped, 7),

    // 8: Listen Together
    IndexedSetting(R.string.lt_server, null, R.string.listen_together, 8),
    IndexedSetting(R.string.lt_auto_approve_joins, null, R.string.settings, 8),
    IndexedSetting(R.string.lt_auto_approve_suggestions, R.string.lt_auto_approve_suggestions_desc, R.string.settings, 8),
    IndexedSetting(R.string.lt_sync_volume, R.string.lt_sync_volume_description, R.string.settings, 8),
    IndexedSetting(R.string.lt_quick_access, R.string.lt_quick_access_description, R.string.settings, 8),
    IndexedSetting(R.string.lt_incognito_in_room, R.string.lt_incognito_in_room_description, R.string.settings, 8),
    IndexedSetting(R.string.lt_add_server, null, R.string.listen_together, 8),

    // 9: Discord Rich Presence
    IndexedSetting(R.string.discord_enable, null, R.string.settings, 9),
    IndexedSetting(R.string.discord_quick_toggle, R.string.discord_quick_toggle_description, R.string.settings, 9),
    IndexedSetting(R.string.discord_refresh_rpc, R.string.discord_refresh_rpc_description, R.string.discord_rich_presence, 9),
    IndexedSetting(R.string.discord_show_artist_icon, R.string.discord_show_artist_icon_description, R.string.discord_rich_presence, 9),
    IndexedSetting(R.string.discord_activity_type, null, R.string.discord_rich_presence, 9),
    IndexedSetting(R.string.discord_advanced_mode, R.string.discord_advanced_mode_description, R.string.advanced, 9),
    IndexedSetting(R.string.discord_activity_name, null, R.string.advanced, 9),
    IndexedSetting(R.string.discord_details_template, null, R.string.advanced, 9),
    IndexedSetting(R.string.discord_state_template, null, R.string.advanced, 9),
    IndexedSetting(R.string.discord_button_1, null, R.string.advanced, 9),
    IndexedSetting(R.string.discord_button_text, null, R.string.advanced, 9),
    IndexedSetting(R.string.discord_button_url, null, R.string.advanced, 9),
    IndexedSetting(R.string.discord_button_2, null, R.string.advanced, 9),

    // 10: System
    IndexedSetting(R.string.android_auto, R.string.android_auto_description, R.string.android_auto, 10),
    IndexedSetting(R.string.ignore_battery_optimizations, null, R.string.service_lifetime, 10),
    IndexedSetting(R.string.invincible_service, R.string.invincible_service_description, R.string.service_lifetime, 10),
    IndexedSetting(R.string.need_help, R.string.need_help_description, R.string.service_lifetime, 10),

    // 11: About
    IndexedSetting(R.string.github, R.string.view_source, R.string.social, 11),
    IndexedSetting(R.string.report_bug, R.string.report_bug_description, R.string.contact, 11),
    IndexedSetting(R.string.request_feature, R.string.redirect_github, R.string.contact, 11),
    IndexedSetting(R.string.check_new_version, R.string.current_version, R.string.version, 11),
    IndexedSetting(R.string.check_updates_on_startup, R.string.check_updates_on_startup_description, R.string.version, 11),
    IndexedSetting(R.string.open_source_licenses, R.string.credits_and_licenses_description, R.string.credits_and_licenses, 11)
)
