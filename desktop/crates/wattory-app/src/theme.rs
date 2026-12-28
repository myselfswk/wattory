use eframe::egui;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum DesktopTheme {
    Dark,
    Light,
}

#[derive(Debug, Clone, Copy)]
pub struct Palette {
    pub canvas_bg: egui::Color32,
    pub sidebar_bg: egui::Color32,
    pub card_bg: egui::Color32,
    pub card_subtle: egui::Color32,
    pub card_border: egui::Color32,
    pub nav_active_bg: egui::Color32,
    pub nav_hover_bg: egui::Color32,
    pub gauge_track: egui::Color32,
    pub gauge_start: egui::Color32,
    pub gauge_mid: egui::Color32,
    pub gauge_end: egui::Color32,
    pub teal_accent: egui::Color32,
    pub blue_accent: egui::Color32,
    pub healthy_green: egui::Color32,
    pub healthy_bg: egui::Color32,
    pub caution_amber: egui::Color32,
    pub critical_red: egui::Color32,
    pub text_primary: egui::Color32,
    pub muted_text: egui::Color32,
    pub switch_off_track: egui::Color32,
    pub switch_off_thumb: egui::Color32,
    pub switch_off_border: egui::Color32,
}

pub fn palette(theme: DesktopTheme) -> Palette {
    match theme {
        DesktopTheme::Dark => Palette {
            canvas_bg: egui::Color32::from_rgb(10, 16, 29),
            sidebar_bg: egui::Color32::from_rgb(14, 22, 38),
            card_bg: egui::Color32::from_rgb(19, 30, 48),
            card_subtle: egui::Color32::from_rgb(26, 40, 63),
            card_border: egui::Color32::from_rgb(34, 51, 78),
            nav_active_bg: egui::Color32::from_rgb(29, 78, 216),
            nav_hover_bg: egui::Color32::from_rgb(24, 37, 58),
            gauge_track: egui::Color32::from_rgb(30, 45, 69),
            gauge_start: egui::Color32::from_rgb(37, 99, 235),
            gauge_mid: egui::Color32::from_rgb(20, 184, 166),
            gauge_end: egui::Color32::from_rgb(34, 197, 94),
            teal_accent: egui::Color32::from_rgb(20, 184, 166),
            blue_accent: egui::Color32::from_rgb(59, 130, 246),
            healthy_green: egui::Color32::from_rgb(34, 197, 94),
            healthy_bg: egui::Color32::from_rgb(10, 54, 43),
            caution_amber: egui::Color32::from_rgb(245, 158, 11),
            critical_red: egui::Color32::from_rgb(239, 68, 68),
            text_primary: egui::Color32::from_rgb(248, 250, 252),
            muted_text: egui::Color32::from_rgb(148, 163, 184),
            switch_off_track: egui::Color32::from_rgb(37, 55, 82),
            switch_off_thumb: egui::Color32::from_rgb(226, 232, 240),
            switch_off_border: egui::Color32::from_rgb(124, 145, 176),
        },
        DesktopTheme::Light => Palette {
            canvas_bg: egui::Color32::from_rgb(243, 246, 245),
            sidebar_bg: egui::Color32::from_rgb(255, 255, 255),
            card_bg: egui::Color32::from_rgb(255, 255, 255),
            card_subtle: egui::Color32::from_rgb(234, 244, 242),
            card_border: egui::Color32::from_rgb(220, 228, 225),
            nav_active_bg: egui::Color32::from_rgb(13, 148, 136),
            nav_hover_bg: egui::Color32::from_rgb(235, 243, 241),
            gauge_track: egui::Color32::from_rgb(220, 229, 226),
            gauge_start: egui::Color32::from_rgb(15, 118, 110),
            gauge_mid: egui::Color32::from_rgb(16, 185, 129),
            gauge_end: egui::Color32::from_rgb(34, 197, 94),
            teal_accent: egui::Color32::from_rgb(13, 148, 136),
            blue_accent: egui::Color32::from_rgb(37, 99, 235),
            healthy_green: egui::Color32::from_rgb(22, 163, 74),
            healthy_bg: egui::Color32::from_rgb(220, 252, 231),
            caution_amber: egui::Color32::from_rgb(217, 119, 6),
            critical_red: egui::Color32::from_rgb(220, 38, 38),
            text_primary: egui::Color32::from_rgb(15, 23, 42),
            muted_text: egui::Color32::from_rgb(85, 101, 117),
            switch_off_track: egui::Color32::from_rgb(212, 222, 219),
            switch_off_thumb: egui::Color32::from_rgb(51, 65, 85),
            switch_off_border: egui::Color32::from_rgb(100, 116, 139),
        },
    }
}

pub fn lerp_color(a: egui::Color32, b: egui::Color32, t: f32) -> egui::Color32 {
    let t = t.clamp(0.0, 1.0);
    let inv = 1.0 - t;
    egui::Color32::from_rgb(
        (f32::from(a.r()) * inv + f32::from(b.r()) * t).round() as u8,
        (f32::from(a.g()) * inv + f32::from(b.g()) * t).round() as u8,
        (f32::from(a.b()) * inv + f32::from(b.b()) * t).round() as u8,
    )
}

pub fn apply_theme(ctx: &egui::Context, theme: DesktopTheme) {
    let pal = palette(theme);
    let egui_theme = match theme {
        DesktopTheme::Dark => egui::Theme::Dark,
        DesktopTheme::Light => egui::Theme::Light,
    };
    let mut style = (*ctx.style_of(egui_theme)).clone();
    style.spacing.item_spacing = egui::vec2(10.0, 8.0);
    style.spacing.button_padding = egui::vec2(12.0, 7.0);
    style.spacing.window_margin = egui::Margin::same(16);

    let mut visuals = match theme {
        DesktopTheme::Dark => egui::Visuals::dark(),
        DesktopTheme::Light => egui::Visuals::light(),
    };

    visuals.panel_fill = pal.canvas_bg;
    visuals.window_fill = pal.card_bg;
    visuals.extreme_bg_color = pal.card_subtle;
    visuals.faint_bg_color = pal.card_subtle;
    visuals.override_text_color = Some(pal.text_primary);
    visuals.selection.bg_fill = pal.nav_active_bg;
    visuals.selection.stroke = egui::Stroke::new(1.0, egui::Color32::WHITE);

    visuals.widgets.noninteractive.bg_fill = pal.card_bg;
    visuals.widgets.noninteractive.bg_stroke = egui::Stroke::new(1.0, pal.card_border);
    visuals.widgets.noninteractive.corner_radius = egui::CornerRadius::same(10);

    visuals.widgets.inactive.bg_fill = pal.card_subtle;
    visuals.widgets.inactive.bg_stroke = egui::Stroke::new(1.0, pal.switch_off_border);
    visuals.widgets.inactive.fg_stroke = egui::Stroke::new(1.4, pal.text_primary);
    visuals.widgets.inactive.corner_radius = egui::CornerRadius::same(8);

    visuals.widgets.hovered.bg_fill = pal.nav_hover_bg;
    visuals.widgets.hovered.bg_stroke = egui::Stroke::new(1.0, pal.teal_accent);
    visuals.widgets.hovered.corner_radius = egui::CornerRadius::same(8);

    visuals.widgets.active.bg_fill = pal.nav_active_bg;
    visuals.widgets.active.corner_radius = egui::CornerRadius::same(8);

    style.visuals = visuals;
    ctx.set_style_of(egui_theme, style);
    ctx.set_theme(egui_theme);
}
