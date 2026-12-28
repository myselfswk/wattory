mod state;
mod theme;
mod views;

use std::sync::Arc;

use eframe::egui;
use state::{DesktopAppState, NavSection};
use theme::{DesktopTheme, apply_theme, palette};
use wattory_widgets::{TrayAction, TrayController, format_compact_summary};

const LOGO_64_RGBA: &[u8] = include_bytes!("../../../assets/icon_64.rgba");

fn app_icon_data() -> Arc<egui::IconData> {
    Arc::new(egui::IconData {
        rgba: LOGO_64_RGBA.to_vec(),
        width: 64,
        height: 64,
    })
}

fn nav_icon(section: NavSection) -> &'static str {
    match section {
        NavSection::Overview => "📊",
        NavSection::Batteries => "🔋",
        NavSection::HealthAndWear => "❤",
        NavSection::Analytics => "📈",
        NavSection::History => "🕒",
        NavSection::PowerAndThermal => "⚡",
        NavSection::WidgetsAndTray => "🗔",
        NavSection::Alerts => "🔔",
        NavSection::Reports => "📄",
        NavSection::Settings => "⚙",
        NavSection::Diagnostics => "ℹ",
    }
}

struct WattoryDesktopApp {
    state: DesktopAppState,
    tray: TrayController,
    applied_theme: Option<DesktopTheme>,
    logo_texture: Option<egui::TextureHandle>,
}

impl WattoryDesktopApp {
    fn new(cc: &eframe::CreationContext<'_>) -> Self {
        let state = DesktopAppState::new_live();
        let tray = TrayController::try_new();
        tray.update_summary(state.active_snapshot());

        let logo_image = egui::ColorImage::from_rgba_unmultiplied([64, 64], LOGO_64_RGBA);
        let logo_texture = Some(cc.egui_ctx.load_texture(
            "wattory_brand_logo",
            logo_image,
            egui::TextureOptions::LINEAR,
        ));

        Self {
            state,
            tray,
            applied_theme: None,
            logo_texture,
        }
    }

    fn handle_shortcuts(&mut self, ctx: &egui::Context) {
        ctx.input(|input| {
            if input.modifiers.ctrl && input.key_pressed(egui::Key::R) {
                self.state.refresh();
                self.tray.update_summary(self.state.active_snapshot());
            }
            if input.modifiers.ctrl && input.key_pressed(egui::Key::D) {
                let next = !self.state.demo_mode;
                self.state.set_demo_mode(next);
                self.tray.update_summary(self.state.active_snapshot());
            }
        });
    }

    fn process_tray_events(&mut self, ctx: &egui::Context) {
        for action in self.tray.poll_actions() {
            match action {
                TrayAction::ToggleMainWindow => {
                    self.state.main_window_visible = !self.state.main_window_visible;
                    ctx.send_viewport_cmd(egui::ViewportCommand::Minimized(
                        !self.state.main_window_visible,
                    ));
                }
                TrayAction::ToggleMiniPanel => {
                    self.state.widget_prefs.mini_panel_visible =
                        !self.state.widget_prefs.mini_panel_visible;
                }
                TrayAction::RefreshNow => {
                    self.state.refresh();
                    self.tray.update_summary(self.state.active_snapshot());
                }
                TrayAction::Quit => {
                    ctx.send_viewport_cmd(egui::ViewportCommand::Close);
                }
            }
        }
    }

    fn render_floating_mini_panel(&mut self, ctx: &egui::Context) {
        if !self.state.widget_prefs.mini_panel_visible {
            return;
        }

        let summary = format_compact_summary(self.state.active_snapshot());
        let level = if self.state.widget_prefs.mini_panel_always_on_top {
            egui::WindowLevel::AlwaysOnTop
        } else {
            egui::WindowLevel::Normal
        };
        let pal = palette(self.state.theme);
        let logo_tex_id = self.logo_texture.as_ref().map(egui::TextureHandle::id);

        let viewport_id = egui::ViewportId::from_hash_of("wattory_floating_mini_panel");
        let builder = egui::ViewportBuilder::default()
            .with_title("Wattory Mini")
            .with_inner_size([276.0, 126.0])
            .with_min_inner_size([220.0, 104.0])
            .with_icon(app_icon_data())
            .with_window_level(level);

        ctx.show_viewport_immediate(viewport_id, builder, |ui, _class| {
            let vp_ctx = ui.ctx().clone();
            if vp_ctx.input(|i| i.viewport().close_requested()) {
                self.state.widget_prefs.mini_panel_visible = false;
            }
            egui::CentralPanel::default()
                .frame(
                    egui::Frame::new()
                        .fill(pal.card_bg)
                        .inner_margin(egui::Margin::same(12)),
                )
                .show(ui, |ui| {
                    ui.horizontal(|ui| {
                        if let Some(tex_id) = logo_tex_id {
                            ui.image((tex_id, egui::vec2(22.0, 22.0)));
                        }
                        ui.label(
                            egui::RichText::new(&summary.primary_line)
                                .size(15.0)
                                .strong()
                                .color(pal.text_primary),
                        );
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            if ui.small_button("×").clicked() {
                                self.state.widget_prefs.mini_panel_visible = false;
                            }
                        });
                    });
                    ui.add_space(4.0);
                    ui.label(
                        egui::RichText::new(&summary.secondary_line)
                            .size(13.0)
                            .color(pal.teal_accent),
                    );
                    ui.add_space(6.0);
                    if ui.small_button("↻ Refresh").clicked() {
                        self.state.refresh();
                        self.tray.update_summary(self.state.active_snapshot());
                    }
                });
        });
    }
}

impl eframe::App for WattoryDesktopApp {
    fn ui(&mut self, ui: &mut egui::Ui, _frame: &mut eframe::Frame) {
        let ctx = ui.ctx().clone();
        if self.applied_theme != Some(self.state.theme) {
            apply_theme(&ctx, self.state.theme);
            self.applied_theme = Some(self.state.theme);
        }

        self.handle_shortcuts(&ctx);
        self.process_tray_events(&ctx);
        if self.state.tick_if_due() {
            self.tray.update_summary(self.state.active_snapshot());
        }
        self.render_floating_mini_panel(&ctx);

        let pal = palette(self.state.theme);

        // Native Styled Left Navigation Rail matching Reference Image 2
        egui::Panel::left("wattory_nav")
            .resizable(false)
            .default_size(226.0)
            .frame(
                egui::Frame::new()
                    .fill(pal.sidebar_bg)
                    .stroke(egui::Stroke::new(1.0, pal.card_border))
                    .inner_margin(egui::Margin::symmetric(14, 16)),
            )
            .show(ui, |ui| {
                // Brand Header with Universal Wattory Logo
                ui.horizontal(|ui| {
                    if let Some(tex) = &self.logo_texture {
                        ui.image((tex.id(), egui::vec2(32.0, 32.0)));
                    }
                    ui.add_space(4.0);
                    ui.vertical(|ui| {
                        ui.label(
                            egui::RichText::new("Wattory")
                                .size(19.0)
                                .strong()
                                .color(pal.text_primary),
                        );
                        ui.label(
                            egui::RichText::new("Battery Intelligence")
                                .size(11.0)
                                .color(pal.muted_text),
                        );
                    });
                });

                ui.add_space(14.0);
                ui.painter().hline(
                    ui.max_rect().x_range(),
                    ui.cursor().top(),
                    egui::Stroke::new(1.0, pal.card_border),
                );
                ui.add_space(10.0);

                egui::ScrollArea::vertical()
                    .id_salt("sidebar_nav_scroll")
                    .show(ui, |ui| {
                        for section in NavSection::ALL {
                            let selected = self.state.selected_nav == section;
                            let desired_size = egui::vec2(ui.available_width(), 36.0);
                            let (rect, resp) =
                                ui.allocate_exact_size(desired_size, egui::Sense::click());

                            if selected {
                                ui.painter().rect_filled(rect, 8.0, pal.nav_active_bg);
                            } else if resp.hovered() {
                                ui.painter().rect_filled(rect, 8.0, pal.nav_hover_bg);
                            }

                            let text_color = if selected {
                                egui::Color32::WHITE
                            } else {
                                pal.text_primary
                            };
                            let icon_color = if selected {
                                egui::Color32::WHITE
                            } else {
                                pal.muted_text
                            };

                            ui.painter().text(
                                egui::pos2(rect.left() + 12.0, rect.center().y),
                                egui::Align2::LEFT_CENTER,
                                nav_icon(section),
                                egui::FontId::proportional(14.0),
                                icon_color,
                            );
                            ui.painter().text(
                                egui::pos2(rect.left() + 36.0, rect.center().y),
                                egui::Align2::LEFT_CENTER,
                                section.label(),
                                egui::FontId::proportional(14.0),
                                text_color,
                            );

                            if resp.clicked() {
                                self.state.selected_nav = section;
                            }
                            ui.add_space(2.0);
                        }

                        ui.add_space(14.0);
                        ui.painter().hline(
                            ui.max_rect().x_range(),
                            ui.cursor().top(),
                            egui::Stroke::new(1.0, pal.card_border),
                        );
                        ui.add_space(10.0);

                        // High-contrast Theme & Preview controls at bottom of sidebar
                        ui.horizontal(|ui| {
                            let next_theme_label = match self.state.theme {
                                DesktopTheme::Dark => "☀ Light Theme",
                                DesktopTheme::Light => "🌙 Dark Theme",
                            };
                            let theme_btn = egui::Button::new(
                                egui::RichText::new(next_theme_label)
                                    .size(12.5)
                                    .strong()
                                    .color(pal.text_primary),
                            )
                            .fill(pal.card_subtle)
                            .stroke(egui::Stroke::new(1.2, pal.switch_off_border))
                            .corner_radius(egui::CornerRadius::same(7));

                            if ui.add(theme_btn).clicked() {
                                self.state.theme = match self.state.theme {
                                    DesktopTheme::Dark => DesktopTheme::Light,
                                    DesktopTheme::Light => DesktopTheme::Dark,
                                };
                            }
                        });
                        ui.add_space(6.0);
                        ui.horizontal(|ui| {
                            ui.label(
                                egui::RichText::new("Sample Preview")
                                    .size(12.5)
                                    .color(pal.muted_text),
                            );
                            ui.with_layout(
                                egui::Layout::right_to_left(egui::Align::Center),
                                |ui| {
                                    let mut demo = self.state.demo_mode;
                                    if views::wattory_switch(ui, &mut demo, pal).changed() {
                                        self.state.set_demo_mode(demo);
                                        self.tray.update_summary(self.state.active_snapshot());
                                    }
                                },
                            );
                        });
                    });
            });

        egui::CentralPanel::default()
            .frame(
                egui::Frame::new()
                    .fill(pal.canvas_bg)
                    .inner_margin(egui::Margin::symmetric(24, 18)),
            )
            .show(ui, |ui| {
                views::render_central_view(
                    ui,
                    &mut self.state,
                    self.tray.is_available(),
                    &self.tray.availability_note,
                );
            });
    }
}

fn main() -> anyhow::Result<()> {
    tracing_subscriber::fmt()
        .with_env_filter(
            tracing_subscriber::EnvFilter::try_from_default_env()
                .unwrap_or_else(|_| tracing_subscriber::EnvFilter::new("info")),
        )
        .init();

    let options = eframe::NativeOptions {
        viewport: egui::ViewportBuilder::default()
            .with_inner_size([1200.0, 780.0])
            .with_min_inner_size([900.0, 600.0])
            .with_icon(app_icon_data())
            .with_title("Wattory"),
        ..Default::default()
    };

    eframe::run_native(
        "Wattory",
        options,
        Box::new(|cc| Ok(Box::new(WattoryDesktopApp::new(cc)))),
    )
    .map_err(|err| anyhow::anyhow!("eframe failed: {err}"))
}
