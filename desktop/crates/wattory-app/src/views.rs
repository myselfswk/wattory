use std::f32::consts::{FRAC_PI_2, TAU};

use eframe::egui;
use egui_plot::{Legend, Line, Plot, PlotPoints, Polygon};
use wattory_analytics::{
    AlertKind, ExportOptions, export_snapshots_csv, export_snapshots_json, smooth_moving_average,
    summarize_power_samples,
};
use wattory_domain::{
    BatterySnapshot, BatteryState, FieldStatus, MetricReading, PowerSourceKind,
    compute_health_estimate,
};

use crate::state::{DesktopAppState, NavSection, TimeRange};
use crate::theme::{DesktopTheme, Palette, lerp_color, palette};

pub fn render_central_view(
    ui: &mut egui::Ui,
    state: &mut DesktopAppState,
    tray_available: bool,
    tray_note: &str,
) {
    let pal = palette(state.theme);

    egui::ScrollArea::vertical()
        .auto_shrink([false, false])
        .show(ui, |ui| {
            ui.add_space(6.0);

            if state.demo_mode {
                egui::Frame::new()
                    .fill(pal.blue_accent.gamma_multiply(0.16))
                    .stroke(egui::Stroke::new(1.0, pal.blue_accent.gamma_multiply(0.45)))
                    .inner_margin(egui::Margin::symmetric(14, 9))
                    .corner_radius(egui::CornerRadius::same(10))
                    .show(ui, |ui| {
                        ui.label(
                            egui::RichText::new("Sample Data Preview Active")
                                .strong()
                                .color(pal.blue_accent),
                        );
                    });
                ui.add_space(10.0);
            }

            if let Some(err) = &state.last_error {
                egui::Frame::new()
                    .fill(pal.critical_red.gamma_multiply(0.14))
                    .stroke(egui::Stroke::new(1.0, pal.critical_red.gamma_multiply(0.5)))
                    .inner_margin(egui::Margin::symmetric(14, 9))
                    .corner_radius(egui::CornerRadius::same(10))
                    .show(ui, |ui| {
                        ui.label(
                            egui::RichText::new(format!("Sensor read error: {err}"))
                                .color(pal.critical_red),
                        );
                    });
                ui.add_space(10.0);
            }

            match state.selected_nav {
                NavSection::Overview => render_overview(ui, state, pal),
                NavSection::Batteries => render_batteries(ui, state, pal),
                NavSection::HealthAndWear => render_health(ui, state, pal),
                NavSection::Analytics => render_analytics(ui, state, pal),
                NavSection::History => render_history(ui, state, pal),
                NavSection::PowerAndThermal => render_power_thermal(ui, state, pal),
                NavSection::WidgetsAndTray => {
                    render_widgets_tray(ui, state, pal, tray_available, tray_note);
                }
                NavSection::Alerts => render_alerts(ui, state, pal),
                NavSection::Reports => render_reports(ui, state, pal),
                NavSection::Settings => render_settings(ui, state, pal),
                NavSection::Diagnostics => render_diagnostics(ui, state, pal),
            }

            ui.add_space(16.0);
        });
}

fn section_card<R>(
    ui: &mut egui::Ui,
    pal: Palette,
    add_contents: impl FnOnce(&mut egui::Ui) -> R,
) -> egui::InnerResponse<R> {
    egui::Frame::new()
        .fill(pal.card_bg)
        .stroke(egui::Stroke::new(1.0, pal.card_border))
        .inner_margin(egui::Margin::same(18))
        .corner_radius(egui::CornerRadius::same(14))
        .show(ui, add_contents)
}

/// High-contrast pill toggle switch clearly visible in both Dark Slate and Warm Light themes.
pub fn wattory_switch(ui: &mut egui::Ui, on: &mut bool, pal: Palette) -> egui::Response {
    let desired_size = egui::vec2(42.0, 22.0);
    let (rect, mut response) = ui.allocate_exact_size(desired_size, egui::Sense::click());
    if response.clicked() {
        *on = !*on;
        response.mark_changed();
    }

    if ui.is_rect_visible(rect) {
        let how_on = ui.ctx().animate_bool_responsive(response.id, *on);
        let radius = 0.5 * rect.height();
        let track_color = lerp_color(pal.switch_off_track, pal.teal_accent, how_on);
        let border_color = lerp_color(pal.switch_off_border, pal.teal_accent, how_on);
        let thumb_color = lerp_color(pal.switch_off_thumb, egui::Color32::WHITE, how_on);

        ui.painter().rect(
            rect,
            radius,
            track_color,
            egui::Stroke::new(1.4, border_color),
            egui::StrokeKind::Inside,
        );

        let circle_x = egui::lerp((rect.left() + radius)..=(rect.right() - radius), how_on);
        let center = egui::pos2(circle_x, rect.center().y);
        ui.painter()
            .circle_filled(center, radius - 3.2, thumb_color);
    }

    response
}

fn wattory_toggle_row(
    ui: &mut egui::Ui,
    pal: Palette,
    on: &mut bool,
    title: &str,
    subtitle: Option<&str>,
) -> bool {
    let mut changed = false;
    ui.horizontal(|ui| {
        ui.vertical(|ui| {
            ui.label(
                egui::RichText::new(title)
                    .size(14.5)
                    .strong()
                    .color(pal.text_primary),
            );
            if let Some(sub) = subtitle {
                ui.label(egui::RichText::new(sub).size(12.0).color(pal.muted_text));
            }
        });
        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
            if wattory_switch(ui, on, pal).changed() {
                changed = true;
            }
        });
    });
    changed
}

fn estimate_mah(
    charge_ah: &MetricReading<f64>,
    energy_wh: &MetricReading<f64>,
    voltage_v: &MetricReading<f64>,
) -> Option<u64> {
    if let Some(ah) = charge_ah.value.filter(|_| charge_ah.status.has_value())
        && ah > 0.0
    {
        return Some((ah * 1000.0).round() as u64);
    }
    if let (Some(wh), Some(v)) = (
        energy_wh.value.filter(|_| energy_wh.status.has_value()),
        voltage_v.value.filter(|_| voltage_v.status.has_value()),
    ) && wh > 0.0
        && v > 1.0
    {
        return Some(((wh / v) * 1000.0).round() as u64);
    }
    None
}

fn classify_charging_tier(state: BatteryState, power_w: Option<f64>) -> Option<&'static str> {
    if state != BatteryState::Charging {
        return None;
    }
    let w = power_w?.abs();
    if w >= 45.0 {
        Some("Rapid Charging")
    } else if w >= 18.0 {
        Some("Fast Charging")
    } else if w >= 5.0 {
        Some("Charging")
    } else if w > 0.1 {
        Some("Slow Charging")
    } else {
        None
    }
}

fn page_header(
    ui: &mut egui::Ui,
    pal: Palette,
    title: &str,
    subtitle: Option<&str>,
    right_ui: impl FnOnce(&mut egui::Ui),
) {
    ui.horizontal(|ui| {
        ui.vertical(|ui| {
            ui.label(
                egui::RichText::new(title)
                    .size(23.0)
                    .strong()
                    .color(pal.text_primary),
            );
            if let Some(sub) = subtitle {
                ui.label(egui::RichText::new(sub).size(12.5).color(pal.muted_text));
            }
        });
        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), right_ui);
    });
    ui.add_space(6.0);
    ui.painter().hline(
        ui.max_rect().x_range(),
        ui.cursor().top(),
        egui::Stroke::new(1.0, pal.card_border),
    );
    ui.add_space(14.0);
}

fn render_overview(ui: &mut egui::Ui, state: &mut DesktopAppState, pal: Palette) {
    let updated_text = state
        .active_snapshot()
        .map(|s| {
            format!(
                "Last Updated: {:02}:{:02}:{:02}",
                s.collected_at.hour(),
                s.collected_at.minute(),
                s.collected_at.second()
            )
        })
        .unwrap_or_else(|| "Checking battery...".to_owned());

    let mut do_refresh = false;
    page_header(ui, pal, "Battery Dashboard", None, |ui| {
        if ui
            .button(egui::RichText::new("↻  Refresh").strong())
            .clicked()
        {
            do_refresh = true;
        }
        ui.add_space(8.0);
        ui.label(
            egui::RichText::new(updated_text)
                .size(13.0)
                .color(pal.muted_text),
        );
    });
    if do_refresh {
        state.refresh();
    }

    let Some(snap) = state.active_snapshot().cloned() else {
        section_card(ui, pal, |ui| {
            ui.label(
                egui::RichText::new("Reading Battery Status")
                    .size(16.0)
                    .strong(),
            );
            ui.label(
                egui::RichText::new("Click Refresh or turn on Sample Preview in Settings.")
                    .color(pal.muted_text),
            );
        });
        return;
    };

    if !snap.is_present {
        section_card(ui, pal, |ui| {
            ui.label(
                egui::RichText::new("No Battery Detected")
                    .size(18.0)
                    .strong(),
            );
            ui.add_space(4.0);
            ui.label(
                egui::RichText::new("No internal battery or UPS was reported on this computer.")
                    .color(pal.muted_text),
            );
        });
        return;
    }

    let avail_w = ui.available_width();

    if avail_w >= 740.0 {
        ui.columns(2, |cols| {
            cols[0].vertical_centered(|ui| {
                ui.add_space(6.0);
                paint_battery_ring_gauge(ui, pal, &snap, 232.0);
            });
            render_hero_metrics_card(&mut cols[1], pal, &snap);
        });
    } else {
        ui.vertical_centered(|ui| {
            paint_battery_ring_gauge(ui, pal, &snap, 210.0);
        });
        ui.add_space(12.0);
        render_hero_metrics_card(ui, pal, &snap);
    }

    ui.add_space(16.0);

    section_card(ui, pal, |ui| {
        ui.horizontal(|ui| {
            let has_power = state.recent_samples.iter().any(|s| s.power_watts.is_some());
            let chart_title = if has_power {
                "Charging & Power History"
            } else {
                "Battery Level History"
            };
            ui.label(
                egui::RichText::new(chart_title)
                    .size(16.0)
                    .strong()
                    .color(pal.text_primary),
            );

            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                egui::ComboBox::from_id_salt("dashboard_range_combo")
                    .selected_text(state.time_range.label())
                    .show_ui(ui, |ui| {
                        for range in [TimeRange::Hour1, TimeRange::Hours24, TimeRange::Days7] {
                            ui.selectable_value(&mut state.time_range, range, range.label());
                        }
                    });
            });
        });

        ui.add_space(10.0);
        render_dashboard_history_plot(ui, state, pal, &snap);
    });

    ui.add_space(16.0);

    render_bottom_summary_tiles(ui, pal, &snap, avail_w);
}

fn render_hero_metrics_card(ui: &mut egui::Ui, pal: Palette, snap: &BatterySnapshot) {
    let health_text = compute_health_estimate(&snap.energy_full_wh, &snap.energy_design_wh)
        .ok()
        .map(|h| format!("{:.0}%", h.health_percent))
        .unwrap_or_else(|| "Not reported".to_owned());

    let capacity_text = match (
        estimate_mah(
            &snap.charge_full_ah,
            &snap.energy_full_wh,
            &snap.voltage_volts,
        )
        .or_else(|| {
            estimate_mah(
                &snap.charge_design_ah,
                &snap.energy_design_wh,
                &snap.voltage_volts,
            )
        }),
        snap.energy_full_wh.value.or(snap.energy_design_wh.value),
    ) {
        (Some(mah), Some(wh)) => format!("{mah} mAh ({wh:.1} Wh)"),
        (Some(mah), None) => format!("{mah} mAh"),
        (None, Some(wh)) => format!("{wh:.1} Wh"),
        (None, None) => "Not reported".to_owned(),
    };

    section_card(ui, pal, |ui| {
        dashboard_metric_row(
            ui,
            pal,
            MetricGlyph::Current,
            "Current",
            &snap.current_amps,
            |v| format!("{:.2} A ({:.0} mA)", v.abs(), (v * 1000.0).abs()),
            true,
        );
        dashboard_metric_row(
            ui,
            pal,
            MetricGlyph::Power,
            "Power",
            &snap.power_watts,
            |v| format!("{:.1} W", v.abs()),
            true,
        );
        dashboard_metric_row(
            ui,
            pal,
            MetricGlyph::Voltage,
            "Voltage",
            &snap.voltage_volts,
            |v| format!("{v:.2} V"),
            true,
        );
        dashboard_metric_row(
            ui,
            pal,
            MetricGlyph::Temperature,
            "Temperature",
            &snap.temperature_c,
            |v| format!("{v:.1} °C"),
            true,
        );

        // Capacity (mAh / Wh) row
        ui.horizontal(|ui| {
            paint_metric_badge(ui, pal, MetricGlyph::Power);
            ui.add_space(6.0);
            ui.label(
                egui::RichText::new("Capacity")
                    .size(14.5)
                    .color(pal.text_primary),
            );
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                ui.label(
                    egui::RichText::new(capacity_text)
                        .size(15.0)
                        .strong()
                        .monospace()
                        .color(pal.text_primary),
                );
            });
        });

        ui.add_space(4.0);
        ui.painter().hline(
            ui.max_rect().x_range(),
            ui.cursor().top(),
            egui::Stroke::new(1.0, pal.card_border.gamma_multiply(0.65)),
        );
        ui.add_space(6.0);

        // Health row
        ui.horizontal(|ui| {
            paint_metric_badge(ui, pal, MetricGlyph::Health);
            ui.add_space(6.0);
            ui.label(
                egui::RichText::new("Health")
                    .size(14.5)
                    .color(pal.text_primary),
            );
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                ui.label(
                    egui::RichText::new(health_text)
                        .size(15.5)
                        .strong()
                        .monospace()
                        .color(pal.text_primary),
                );
            });
        });
    });
}

#[derive(Clone, Copy)]
enum MetricGlyph {
    Current,
    Power,
    Voltage,
    Temperature,
    Health,
}

fn paint_metric_badge(ui: &mut egui::Ui, pal: Palette, glyph: MetricGlyph) {
    let (rect, _) = ui.allocate_exact_size(egui::vec2(26.0, 26.0), egui::Sense::hover());
    let painter = ui.painter();
    let c = rect.center();
    painter.circle_filled(c, 13.0, pal.card_subtle);

    let icon_str = match glyph {
        MetricGlyph::Current => "⚡",
        MetricGlyph::Power => "🔋",
        MetricGlyph::Voltage => "〰",
        MetricGlyph::Temperature => "🌡",
        MetricGlyph::Health => "❤",
    };
    let tint = match glyph {
        MetricGlyph::Current | MetricGlyph::Voltage => pal.blue_accent,
        MetricGlyph::Power | MetricGlyph::Health => pal.teal_accent,
        MetricGlyph::Temperature => pal.healthy_green,
    };
    painter.text(
        c,
        egui::Align2::CENTER_CENTER,
        icon_str,
        egui::FontId::proportional(13.0),
        tint,
    );
}

fn dashboard_metric_row<T: std::fmt::Debug>(
    ui: &mut egui::Ui,
    pal: Palette,
    glyph: MetricGlyph,
    label: &str,
    reading: &MetricReading<T>,
    fmt_fn: impl FnOnce(&T) -> String,
    show_divider: bool,
) {
    let val_text = if let Some(val) = &reading.value
        && reading.status.has_value()
    {
        fmt_fn(val)
    } else if reading.status == FieldStatus::NotPresent {
        "Not present".to_owned()
    } else {
        "Not reported".to_owned()
    };

    ui.horizontal(|ui| {
        paint_metric_badge(ui, pal, glyph);
        ui.add_space(6.0);
        ui.label(
            egui::RichText::new(label)
                .size(14.5)
                .color(pal.text_primary),
        );

        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
            let value_color = if reading.is_valid() {
                pal.text_primary
            } else {
                pal.muted_text
            };
            ui.label(
                egui::RichText::new(val_text)
                    .size(15.0)
                    .strong()
                    .monospace()
                    .color(value_color),
            );
        });
    });

    if show_divider {
        ui.add_space(4.0);
        ui.painter().hline(
            ui.max_rect().x_range(),
            ui.cursor().top(),
            egui::Stroke::new(1.0, pal.card_border.gamma_multiply(0.65)),
        );
        ui.add_space(6.0);
    }
}

fn paint_battery_ring_gauge(
    ui: &mut egui::Ui,
    pal: Palette,
    snap: &BatterySnapshot,
    diameter: f32,
) {
    let (rect, response) =
        ui.allocate_exact_size(egui::vec2(diameter, diameter), egui::Sense::hover());
    let painter = ui.painter();
    let center = rect.center();
    let stroke_w = 16.0;
    let radius = (diameter * 0.5) - stroke_w;

    painter.circle_stroke(center, radius, egui::Stroke::new(stroke_w, pal.gauge_track));

    let pct_opt = snap
        .percent
        .value
        .filter(|_| snap.percent.status.has_value())
        .map(|v| (v as f32).clamp(0.0, 100.0));

    if let Some(pct) = pct_opt
        && pct > 0.2
    {
        let frac = pct / 100.0;
        let steps = ((frac * 84.0).ceil() as usize).max(4);
        let start_angle = -FRAC_PI_2;
        let total_sweep = TAU * frac;

        for i in 0..steps {
            let t0 = i as f32 / steps as f32;
            let t1 = (i + 1) as f32 / steps as f32;
            let a0 = start_angle + total_sweep * t0;
            let a1 = start_angle + total_sweep * t1;
            let p0 = center + egui::vec2(a0.cos(), a0.sin()) * radius;
            let p1 = center + egui::vec2(a1.cos(), a1.sin()) * radius;

            let mid_t = (t0 + t1) * 0.5;
            let seg_color = if mid_t < 0.5 {
                lerp_color(pal.gauge_start, pal.gauge_mid, mid_t * 2.0)
            } else {
                lerp_color(pal.gauge_mid, pal.gauge_end, (mid_t - 0.5) * 2.0)
            };

            painter.line_segment([p0, p1], egui::Stroke::new(stroke_w, seg_color));
            if i == 0 {
                painter.circle_filled(p0, stroke_w * 0.5, seg_color);
            }
            if i + 1 == steps {
                painter.circle_filled(p1, stroke_w * 0.5, seg_color);
            }
        }
    }

    let bat_w = 22.0;
    let bat_h = 34.0;
    let bat_center = center - egui::vec2(0.0, diameter * 0.19);
    let bat_rect = egui::Rect::from_center_size(bat_center, egui::vec2(bat_w, bat_h));
    let cap_rect = egui::Rect::from_center_size(
        egui::pos2(bat_center.x, bat_rect.top() - 2.5),
        egui::vec2(10.0, 3.5),
    );
    painter.rect_filled(cap_rect, 1.5, pal.gauge_mid);
    painter.rect_filled(bat_rect, 4.5, pal.gauge_mid.gamma_multiply(0.18));
    painter.rect_stroke(
        bat_rect,
        4.5,
        egui::Stroke::new(2.0, pal.gauge_mid),
        egui::StrokeKind::Inside,
    );

    let fill_frac = pct_opt.unwrap_or(0.0) / 100.0;
    let inner = bat_rect.shrink(3.2);
    let fill_h = (inner.height() * fill_frac.clamp(0.12, 1.0)).max(2.0);
    let fill_rect =
        egui::Rect::from_min_max(egui::pos2(inner.left(), inner.bottom() - fill_h), inner.max);
    painter.rect_filled(fill_rect, 2.5, pal.gauge_end);

    let pct_str = pct_opt
        .map(|p| format!("{p:.0}%"))
        .unwrap_or_else(|| "--".to_owned());
    painter.text(
        center + egui::vec2(0.0, 10.0),
        egui::Align2::CENTER_CENTER,
        pct_str,
        egui::FontId::proportional(40.0),
        pal.text_primary,
    );

    let state_color = match snap.state {
        BatteryState::Charging | BatteryState::Full => pal.healthy_green,
        BatteryState::Discharging => pal.teal_accent,
        _ => pal.muted_text,
    };
    let status_label = classify_charging_tier(snap.state, snap.power_watts.value)
        .map(str::to_owned)
        .unwrap_or_else(|| format!("{:?}", snap.state));

    painter.text(
        center + egui::vec2(0.0, 42.0),
        egui::Align2::CENTER_CENTER,
        status_label,
        egui::FontId::proportional(15.0),
        state_color,
    );

    response.on_hover_text(&snap.name);
}

fn render_dashboard_history_plot(
    ui: &mut egui::Ui,
    state: &DesktopAppState,
    pal: Palette,
    snap: &BatterySnapshot,
) {
    let power_samples: Vec<f64> = state
        .recent_samples
        .iter()
        .rev()
        .filter_map(|s| s.power_watts.map(f64::abs))
        .collect();

    let (raw_series, y_label, line_name, line_color) = if power_samples.len() >= 2 {
        (
            power_samples,
            "Power (W)",
            "Battery Power (W)",
            pal.blue_accent,
        )
    } else {
        let mut pct_samples: Vec<f64> = state
            .recent_samples
            .iter()
            .rev()
            .filter_map(|s| s.percent)
            .collect();
        if pct_samples.len() < 2
            && let Some(p) = snap.percent.value
        {
            pct_samples = vec![p, p];
        }
        (
            pct_samples,
            "Charge (%)",
            "Battery Level (%)",
            pal.teal_accent,
        )
    };

    if raw_series.is_empty() {
        ui.label(
            egui::RichText::new("Collecting readings to plot history curve...")
                .color(pal.muted_text),
        );
        return;
    }

    let series = if state.show_smoothed_chart {
        smooth_moving_average(&raw_series, 3)
    } else {
        raw_series
    };

    let line_pts: Vec<[f64; 2]> = series
        .iter()
        .enumerate()
        .map(|(i, v)| [i as f64, *v])
        .collect();

    let mut poly_pts: Vec<[f64; 2]> = Vec::with_capacity(line_pts.len() + 2);
    if let (Some(first), Some(last)) = (line_pts.first(), line_pts.last()) {
        poly_pts.push([first[0], 0.0]);
        poly_pts.extend_from_slice(&line_pts);
        poly_pts.push([last[0], 0.0]);
    }

    Plot::new("dashboard_history_plot")
        .height(190.0)
        .show_axes([true, true])
        .allow_scroll(false)
        .allow_zoom(false)
        .allow_drag(false)
        .y_axis_label(y_label)
        .x_axis_label("Time (Oldest → Latest)")
        .show(ui, |plot_ui| {
            if poly_pts.len() >= 4 {
                plot_ui.polygon(
                    Polygon::new("Area", PlotPoints::new(poly_pts))
                        .fill_color(line_color.gamma_multiply(0.16))
                        .stroke(egui::Stroke::NONE),
                );
            }
            plot_ui.line(
                Line::new(line_name, PlotPoints::new(line_pts))
                    .color(line_color)
                    .width(2.4),
            );
        });
}

fn render_bottom_summary_tiles(
    ui: &mut egui::Ui,
    pal: Palette,
    snap: &BatterySnapshot,
    avail_w: f32,
) {
    let time_to_100 = snap
        .time_to_full_seconds
        .value
        .filter(|_| snap.time_to_full_seconds.status.has_value())
        .map(format_duration_secs)
        .unwrap_or_else(|| {
            if snap.state == BatteryState::Full {
                "Full".to_owned()
            } else {
                "--".to_owned()
            }
        });

    let time_to_80 = snap
        .time_to_full_seconds
        .value
        .filter(|_| snap.time_to_full_seconds.status.has_value())
        .and_then(|ttf| {
            let pct = snap.percent.value?;
            if pct >= 80.0 {
                Some("Reached".to_owned())
            } else {
                let rem_total = (100.0 - pct).max(1.0);
                let rem_80 = (80.0 - pct).max(0.0);
                Some(format_duration_secs(
                    ((ttf as f64) * (rem_80 / rem_total)).round() as u64,
                ))
            }
        })
        .unwrap_or_else(|| {
            if snap.percent.value.is_some_and(|p| p >= 80.0) {
                "Reached".to_owned()
            } else {
                "--".to_owned()
            }
        });

    let runtime = snap
        .time_to_empty_seconds
        .value
        .filter(|_| snap.time_to_empty_seconds.status.has_value())
        .map(format_duration_secs)
        .unwrap_or_else(|| {
            if snap.state == BatteryState::Charging || snap.state == BatteryState::Full {
                "Plugged In".to_owned()
            } else {
                "--".to_owned()
            }
        });

    let source_text = match snap.source_kind {
        PowerSourceKind::Ac => "AC Charger",
        PowerSourceKind::Usb => "USB Power",
        PowerSourceKind::Wireless => "Wireless",
        PowerSourceKind::Battery => "On Battery",
        PowerSourceKind::Ups => "UPS Power",
        PowerSourceKind::Unknown => "Unknown",
    };

    let tiles = [
        ("🕒", pal.blue_accent, "Time to 80%", time_to_80.as_str()),
        ("🏁", pal.teal_accent, "Time to 100%", time_to_100.as_str()),
        (
            "🔋",
            pal.healthy_green,
            "Estimated Runtime",
            runtime.as_str(),
        ),
        ("🔌", pal.blue_accent, "Charging Source", source_text),
    ];

    if avail_w >= 820.0 {
        ui.columns(4, |cols| {
            for (idx, (icon, tint, label, val)) in tiles.iter().enumerate() {
                summary_tile(&mut cols[idx], pal, icon, *tint, label, val);
            }
        });
    } else {
        ui.columns(2, |cols| {
            summary_tile(
                &mut cols[0],
                pal,
                tiles[0].0,
                tiles[0].1,
                tiles[0].2,
                tiles[0].3,
            );
            summary_tile(
                &mut cols[1],
                pal,
                tiles[1].0,
                tiles[1].1,
                tiles[1].2,
                tiles[1].3,
            );
        });
        ui.add_space(10.0);
        ui.columns(2, |cols| {
            summary_tile(
                &mut cols[0],
                pal,
                tiles[2].0,
                tiles[2].1,
                tiles[2].2,
                tiles[2].3,
            );
            summary_tile(
                &mut cols[1],
                pal,
                tiles[3].0,
                tiles[3].1,
                tiles[3].2,
                tiles[3].3,
            );
        });
    }
}

fn summary_tile(
    ui: &mut egui::Ui,
    pal: Palette,
    icon: &str,
    tint: egui::Color32,
    label: &str,
    value: &str,
) {
    section_card(ui, pal, |ui| {
        ui.vertical_centered(|ui| {
            ui.label(egui::RichText::new(icon).size(20.0).color(tint));
            ui.add_space(4.0);
            ui.label(egui::RichText::new(label).size(12.0).color(pal.muted_text));
            ui.add_space(2.0);
            ui.label(
                egui::RichText::new(value)
                    .size(16.5)
                    .strong()
                    .color(pal.text_primary),
            );
        });
    });
}

fn render_batteries(ui: &mut egui::Ui, state: &mut DesktopAppState, pal: Palette) {
    page_header(
        ui,
        pal,
        "Batteries & UPS Devices",
        Some("Switch between internal batteries and external UPS units"),
        |_| {},
    );

    section_card(ui, pal, |ui| {
        if state.snapshots.is_empty() {
            ui.label(egui::RichText::new("No batteries found.").color(pal.muted_text));
            return;
        }

        egui::Grid::new("batteries_table")
            .num_columns(5)
            .spacing([22.0, 10.0])
            .striped(true)
            .show(ui, |ui| {
                ui.strong("Active");
                ui.strong("Device");
                ui.strong("Name");
                ui.strong("Status");
                ui.strong("Charge");
                ui.end_row();

                for idx in 0..state.snapshots.len() {
                    let snap = &state.snapshots[idx];
                    let selected = state.selected_battery_idx == idx;
                    if ui
                        .selectable_label(selected, if selected { "● Active" } else { "Select" })
                        .clicked()
                    {
                        state.selected_battery_idx = idx;
                    }
                    ui.monospace(&snap.battery_id);
                    ui.label(&snap.name);
                    ui.label(format!("{:?} • {:?}", snap.source_kind, snap.state));
                    ui.strong(
                        snap.percent
                            .value
                            .map(|p| format!("{p:.0}%"))
                            .unwrap_or_else(|| "--".to_owned()),
                    );
                    ui.end_row();
                }
            });
    });
}

fn render_health(ui: &mut egui::Ui, state: &DesktopAppState, pal: Palette) {
    page_header(
        ui,
        pal,
        "Battery Health & Capacity",
        Some("Design capacity, full-charge capacity, and cycle count"),
        |_| {},
    );

    let Some(snap) = state.active_snapshot() else {
        section_card(ui, pal, |ui| {
            ui.label("No active battery selected.");
        });
        return;
    };

    let design_mah = estimate_mah(
        &snap.charge_design_ah,
        &snap.energy_design_wh,
        &snap.voltage_volts,
    );
    let full_mah = estimate_mah(
        &snap.charge_full_ah,
        &snap.energy_full_wh,
        &snap.voltage_volts,
    );

    section_card(ui, pal, |ui| {
        match compute_health_estimate(&snap.energy_full_wh, &snap.energy_design_wh) {
            Ok(est) => {
                let health_color = if est.health_percent >= 80.0 {
                    pal.healthy_green
                } else if est.health_percent >= 65.0 {
                    pal.caution_amber
                } else {
                    pal.critical_red
                };

                ui.horizontal(|ui| {
                    ui.label(
                        egui::RichText::new(format!("{:.1}%", est.health_percent))
                            .size(34.0)
                            .strong()
                            .color(health_color),
                    );
                    ui.add_space(10.0);
                    ui.vertical(|ui| {
                        ui.label(
                            egui::RichText::new(if est.health_percent >= 80.0 {
                                "Healthy"
                            } else {
                                "Moderate Wear"
                            })
                            .size(16.0)
                            .strong(),
                        );
                        ui.label(
                            egui::RichText::new(format!("Capacity Loss: {:.1}%", est.wear_percent))
                                .size(12.5)
                                .color(pal.muted_text),
                        );
                    });
                });

                ui.add_space(12.0);
                let progress = (est.health_percent as f32 / 100.0).clamp(0.0, 1.0);
                ui.add(egui::ProgressBar::new(progress).fill(health_color));

                if est.health_percent >= 80.0 {
                    ui.add_space(10.0);
                    egui::Frame::new()
                        .fill(pal.healthy_bg)
                        .inner_margin(egui::Margin::symmetric(12, 8))
                        .corner_radius(egui::CornerRadius::same(8))
                        .show(ui, |ui| {
                            ui.label(
                                egui::RichText::new("✓ Your battery is in good condition.")
                                    .color(pal.healthy_green)
                                    .strong(),
                            );
                        });
                }
            }
            Err(_) => {
                ui.label(
                    egui::RichText::new("Health Percentage Not Reported")
                        .size(17.0)
                        .strong(),
                );
            }
        }

        ui.add_space(16.0);
        egui::Grid::new("health_grid")
            .num_columns(2)
            .spacing([28.0, 10.0])
            .striped(true)
            .show(ui, |ui| {
                ui.label("Design Capacity");
                ui.strong(format_cap_pair(design_mah, snap.energy_design_wh.value));
                ui.end_row();

                ui.label("Full Charge Capacity");
                ui.strong(format_cap_pair(full_mah, snap.energy_full_wh.value));
                ui.end_row();

                ui.label("Cycle Count");
                ui.strong(
                    snap.cycle_count
                        .value
                        .map(|c| format!("{c} cycles"))
                        .unwrap_or_else(|| "Not reported".to_owned()),
                );
                ui.end_row();
            });
    });
}

fn format_cap_pair(mah: Option<u64>, wh: Option<f64>) -> String {
    match (mah, wh) {
        (Some(m), Some(w)) => format!("{m} mAh ({w:.1} Wh)"),
        (Some(m), None) => format!("{m} mAh"),
        (None, Some(w)) => format!("{w:.1} Wh"),
        (None, None) => "Not reported".to_owned(),
    }
}

fn render_analytics(ui: &mut egui::Ui, state: &mut DesktopAppState, pal: Palette) {
    let mut chosen_range = state.time_range;
    page_header(ui, pal, "Charging Analytics", None, |ui| {
        for range in [TimeRange::Days7, TimeRange::Hours24, TimeRange::Hour1] {
            if ui
                .selectable_label(chosen_range == range, range.label())
                .clicked()
            {
                chosen_range = range;
            }
        }
    });
    state.time_range = chosen_range;

    section_card(ui, pal, |ui| {
        wattory_toggle_row(
            ui,
            pal,
            &mut state.show_smoothed_chart,
            "Smooth Chart Curve",
            Some("Apply moving-average smoothing to reduce sensor noise"),
        );

        let watts: Vec<f64> = state
            .recent_samples
            .iter()
            .rev()
            .filter_map(|s| s.power_watts)
            .collect();
        let summary = summarize_power_samples(&watts);
        if let (Some(avg), Some(peak)) = (summary.average_watts, summary.peak_watts) {
            ui.add_space(6.0);
            ui.label(
                egui::RichText::new(format!(
                    "Average Power: {:.2} W • Peak Power: {:.2} W ({} samples)",
                    avg.abs(),
                    peak.abs(),
                    summary.sample_count
                ))
                .color(pal.teal_accent),
            );
        }

        ui.add_space(12.0);
        render_level_plot(
            ui,
            state,
            pal,
            &format!("Battery Level ({})", state.time_range.label()),
        );
    });
}

fn render_history(ui: &mut egui::Ui, state: &DesktopAppState, pal: Palette) {
    page_header(
        ui,
        pal,
        "Charging & Drain History",
        Some("Logged charging and discharging sessions"),
        |_| {},
    );

    section_card(ui, pal, |ui| {
        if state.recent_sessions.is_empty() {
            ui.label(egui::RichText::new("No sessions recorded yet.").color(pal.muted_text));
            return;
        }

        egui::Grid::new("history_table")
            .num_columns(5)
            .spacing([22.0, 8.0])
            .striped(true)
            .show(ui, |ui| {
                ui.strong("Session");
                ui.strong("Source");
                ui.strong("Started");
                ui.strong("Start");
                ui.strong("End");
                ui.end_row();

                for s in &state.recent_sessions {
                    ui.strong(&s.session_type);
                    ui.label(&s.source_kind);
                    ui.monospace(s.started_at.chars().take(16).collect::<String>());
                    ui.label(
                        s.start_percent
                            .map(|v| format!("{v:.0}%"))
                            .unwrap_or_else(|| "--".to_owned()),
                    );
                    ui.label(
                        s.end_percent
                            .map(|v| format!("{v:.0}%"))
                            .unwrap_or_else(|| "--".to_owned()),
                    );
                    ui.end_row();
                }
            });
    });
}

fn render_power_thermal(ui: &mut egui::Ui, state: &DesktopAppState, pal: Palette) {
    page_header(
        ui,
        pal,
        "Power & Thermal",
        Some("Live power draw, temperature, and estimated time remaining"),
        |_| {},
    );

    let Some(snap) = state.active_snapshot() else {
        section_card(ui, pal, |ui| {
            ui.label("No active battery selected.");
        });
        return;
    };

    section_card(ui, pal, |ui| {
        egui::Grid::new("power_thermal_grid")
            .num_columns(2)
            .spacing([28.0, 10.0])
            .striped(true)
            .show(ui, |ui| {
                metric_grid_row(ui, "Power", &snap.power_watts, |v| {
                    format!("{:.2} W", v.abs())
                });
                metric_grid_row(ui, "Voltage", &snap.voltage_volts, |v| format!("{v:.2} V"));
                metric_grid_row(ui, "Current", &snap.current_amps, |v| {
                    format!("{:.2} A ({:.0} mA)", v.abs(), (v * 1000.0).abs())
                });
                metric_grid_row(ui, "Temperature", &snap.temperature_c, |v| {
                    format!("{v:.1} °C")
                });
                metric_grid_row(ui, "Estimated Runtime", &snap.time_to_empty_seconds, |v| {
                    format_duration_secs(*v)
                });
                metric_grid_row(ui, "Time to Full", &snap.time_to_full_seconds, |v| {
                    format_duration_secs(*v)
                });
            });
    });
}

fn render_widgets_tray(
    ui: &mut egui::Ui,
    state: &mut DesktopAppState,
    pal: Palette,
    tray_available: bool,
    tray_note: &str,
) {
    page_header(
        ui,
        pal,
        "System Tray & Mini-Panel",
        Some("Quick-glance battery widget and tray controls"),
        |_| {},
    );

    section_card(ui, pal, |ui| {
        ui.label(
            egui::RichText::new(format!(
                "System Tray: {}",
                if tray_available { "Active" } else { tray_note }
            ))
            .strong()
            .color(if tray_available {
                pal.healthy_green
            } else {
                pal.caution_amber
            }),
        );
        ui.add_space(12.0);

        wattory_toggle_row(
            ui,
            pal,
            &mut state.widget_prefs.mini_panel_visible,
            "Floating Mini-Panel",
            Some("Show compact movable battery widget on your desktop"),
        );
        ui.add_space(8.0);
        wattory_toggle_row(
            ui,
            pal,
            &mut state.widget_prefs.mini_panel_always_on_top,
            "Always on Top",
            Some("Keep mini-panel visible over other windows"),
        );
        ui.add_space(8.0);
        wattory_toggle_row(
            ui,
            pal,
            &mut state.widget_prefs.start_minimized,
            "Start Minimized",
            Some("Launch directly into the system tray"),
        );
        ui.add_space(8.0);
        wattory_toggle_row(
            ui,
            pal,
            &mut state.widget_prefs.close_to_tray,
            "Close to System Tray",
            Some("Keep monitoring in the tray when closing the main window"),
        );
        ui.add_space(10.0);
        ui.add(
            egui::Slider::new(&mut state.widget_prefs.mini_panel_opacity, 0.5..=1.0)
                .text("Mini-Panel Opacity"),
        );
    });
}

fn render_alerts(ui: &mut egui::Ui, state: &mut DesktopAppState, pal: Palette) {
    page_header(
        ui,
        pal,
        "Battery Alerts",
        Some("Configure charge-level and thermal notifications"),
        |_| {},
    );

    let temp_supported = state
        .active_snapshot()
        .is_some_and(|s| s.capabilities.supports_temperature);

    section_card(ui, pal, |ui| {
        wattory_toggle_row(
            ui,
            pal,
            &mut state.quiet_hours.enabled,
            "Quiet Hours (22:00 – 07:00)",
            Some("Pause alerts overnight"),
        );
        ui.add_space(12.0);

        for rule in &mut state.alert_rules {
            let is_temp = rule.kind == AlertKind::HighTemperature;
            let allowed = !is_temp || temp_supported;
            ui.add_enabled_ui(allowed, |ui| {
                let sub = if allowed {
                    format!("Threshold: {:.0}", rule.threshold)
                } else {
                    "Temperature sensor not available on this device".to_owned()
                };
                wattory_toggle_row(ui, pal, &mut rule.enabled, &rule.label, Some(&sub));
            });
            ui.add_space(6.0);
        }

        if !state.triggered_alerts.is_empty() {
            ui.add_space(12.0);
            ui.strong("Recent Alerts");
            for alert in state.triggered_alerts.iter().rev().take(10) {
                ui.label(format!("• {}", alert.message));
            }
        }
    });
}

fn render_reports(ui: &mut egui::Ui, state: &mut DesktopAppState, pal: Palette) {
    page_header(
        ui,
        pal,
        "Export Reports",
        Some("Export local battery telemetry as CSV or JSON"),
        |_| {},
    );

    section_card(ui, pal, |ui| {
        wattory_toggle_row(
            ui,
            pal,
            &mut state.redact_exports,
            "Hide Device Identifiers",
            Some("Replace hardware IDs with generic labels in exported files"),
        );
        ui.add_space(12.0);

        let opts = ExportOptions {
            redact_identifiers: state.redact_exports,
        };

        ui.horizontal(|ui| {
            if ui.button("Export CSV Preview").clicked() {
                state.last_export_preview = Some(export_snapshots_csv(&state.snapshots, opts));
            }
            if ui.button("Export JSON Preview").clicked() {
                state.last_export_preview = export_snapshots_json(&state.snapshots, opts).ok();
            }
        });

        if let Some(preview) = &state.last_export_preview {
            ui.add_space(12.0);
            egui::Frame::new()
                .fill(pal.card_subtle)
                .inner_margin(egui::Margin::same(12))
                .corner_radius(egui::CornerRadius::same(8))
                .show(ui, |ui| {
                    egui::ScrollArea::vertical()
                        .max_height(260.0)
                        .show(ui, |ui| {
                            ui.monospace(preview);
                        });
                });
        }
    });
}

fn render_settings(ui: &mut egui::Ui, state: &mut DesktopAppState, pal: Palette) {
    page_header(
        ui,
        pal,
        "Settings",
        Some("Appearance, preview mode, and local history"),
        |_| {},
    );

    section_card(ui, pal, |ui| {
        ui.strong("Theme");
        ui.add_space(8.0);
        ui.horizontal(|ui| {
            theme_choice_pill(
                ui,
                pal,
                &mut state.theme,
                DesktopTheme::Dark,
                "🌙  Dark Slate",
            );
            theme_choice_pill(
                ui,
                pal,
                &mut state.theme,
                DesktopTheme::Light,
                "☀  Warm Light",
            );
        });

        ui.add_space(16.0);
        let mut demo = state.demo_mode;
        if wattory_toggle_row(
            ui,
            pal,
            &mut demo,
            "Sample Data Preview",
            Some("Preview dashboard with multi-battery and UPS sample data"),
        ) {
            state.set_demo_mode(demo);
        }

        ui.add_space(16.0);
        ui.strong("History & Storage");
        ui.add_space(6.0);
        if ui
            .button(format!(
                "Clear Saved History ({} samples)",
                state.recent_samples.len()
            ))
            .clicked()
        {
            state.clear_history();
        }
    });
}

fn theme_choice_pill(
    ui: &mut egui::Ui,
    pal: Palette,
    current: &mut DesktopTheme,
    target: DesktopTheme,
    label: &str,
) {
    let selected = *current == target;
    let fill = if selected {
        pal.nav_active_bg
    } else {
        pal.card_subtle
    };
    let text_col = if selected {
        egui::Color32::WHITE
    } else {
        pal.text_primary
    };
    let border = if selected {
        pal.nav_active_bg
    } else {
        pal.switch_off_border
    };

    let btn = egui::Button::new(egui::RichText::new(label).strong().color(text_col))
        .fill(fill)
        .stroke(egui::Stroke::new(1.2, border))
        .corner_radius(egui::CornerRadius::same(8));
    if ui.add(btn).clicked() {
        *current = target;
    }
}

fn render_diagnostics(ui: &mut egui::Ui, state: &DesktopAppState, pal: Palette) {
    page_header(
        ui,
        pal,
        "Battery & Sensor Info",
        Some("Hardware details and supported sensors on this computer"),
        |_| {},
    );

    let Some(snap) = state.active_snapshot() else {
        section_card(ui, pal, |ui| {
            ui.label("No battery reading available.");
        });
        return;
    };

    let rated_mah = estimate_mah(
        &snap.charge_design_ah,
        &snap.energy_design_wh,
        &snap.voltage_volts,
    );
    let current_mah = estimate_mah(&snap.charge_ah, &snap.energy_wh, &snap.voltage_volts);

    section_card(ui, pal, |ui| {
        ui.strong("Battery Hardware");
        ui.add_space(8.0);
        egui::Grid::new("friendly_hw_grid")
            .num_columns(2)
            .spacing([28.0, 8.0])
            .striped(true)
            .show(ui, |ui| {
                ui.label("Battery Name");
                ui.strong(&snap.name);
                ui.end_row();

                ui.label("Status");
                ui.strong(format!("{:?}", snap.state));
                ui.end_row();

                ui.label("Rated Capacity");
                ui.strong(format_cap_pair(rated_mah, snap.energy_design_wh.value));
                ui.end_row();

                ui.label("Remaining Charge");
                ui.strong(format_cap_pair(current_mah, snap.energy_wh.value));
                ui.end_row();
            });

        ui.add_space(16.0);
        ui.strong("Sensor Support");
        ui.add_space(8.0);
        let caps = &snap.capabilities;
        egui::Grid::new("sensor_support_grid")
            .num_columns(2)
            .spacing([28.0, 8.0])
            .striped(true)
            .show(ui, |ui| {
                support_row(ui, pal, "Voltage Sensor", caps.supports_voltage);
                support_row(
                    ui,
                    pal,
                    "Power / Current Sensor",
                    caps.supports_power || caps.supports_current,
                );
                support_row(
                    ui,
                    pal,
                    "Battery Capacity",
                    caps.supports_design_capacity || caps.supports_full_capacity,
                );
                support_row(ui, pal, "Temperature Sensor", caps.supports_temperature);
                support_row(ui, pal, "Cycle Counter", caps.supports_cycle_count);
            });

        if !snap.raw_readings.is_empty() {
            ui.add_space(14.0);
            egui::CollapsingHeader::new("Technical Sensor Details")
                .default_open(false)
                .show(ui, |ui| {
                    egui::Grid::new("tech_diag_grid")
                        .num_columns(2)
                        .spacing([20.0, 6.0])
                        .striped(true)
                        .show(ui, |ui| {
                            for (k, v) in &snap.raw_readings {
                                ui.label(humanize_desktop_raw_key(k));
                                ui.monospace(v);
                                ui.end_row();
                            }
                        });
                });
        }
    });
}

fn support_row(ui: &mut egui::Ui, pal: Palette, label: &str, supported: bool) {
    ui.label(label);
    if supported {
        ui.label(
            egui::RichText::new("Supported")
                .strong()
                .color(pal.healthy_green),
        );
    } else {
        ui.label(egui::RichText::new("Not exposed").color(pal.muted_text));
    }
    ui.end_row();
}

fn humanize_desktop_raw_key(key: &str) -> &'static str {
    match key {
        "battery_crate.state" => "Power State",
        "battery_crate.soc_ratio" => "Charge Ratio",
        "battery_crate.voltage_v" => "Voltage Sensor (V)",
        "battery_crate.energy_rate_w" => "Power Rate (W)",
        "win32.ACLineStatus" | "ACLineStatus" => "AC Power Line",
        "win32.BatteryFlag" | "BatteryFlag" => "System Battery Flag",
        "BatteryLifePercent" => "System Charge (%)",
        "BatteryLifeTime" => "System Runtime (s)",
        "upower_path" => "Device Path",
        "sysfs_status" | "sysfs_node" => "Kernel Power Node",
        _ => "Sensor Field",
    }
}

fn render_level_plot(ui: &mut egui::Ui, state: &DesktopAppState, pal: Palette, title: &str) {
    ui.strong(title);
    ui.add_space(6.0);
    let raw: Vec<f64> = state
        .recent_samples
        .iter()
        .rev()
        .filter_map(|s| s.percent)
        .collect();
    let series = if state.show_smoothed_chart {
        smooth_moving_average(&raw, 3)
    } else {
        raw
    };
    let pts: Vec<[f64; 2]> = series
        .into_iter()
        .enumerate()
        .map(|(i, p)| [i as f64, p])
        .collect();

    if pts.len() < 2 {
        ui.label(
            egui::RichText::new("Keep Wattory open to record curve points.").color(pal.muted_text),
        );
        return;
    }

    Plot::new("analytics_level_plot")
        .height(220.0)
        .legend(Legend::default())
        .x_axis_label("Samples")
        .y_axis_label("Charge (%)")
        .show(ui, |plot_ui| {
            plot_ui.line(
                Line::new("Battery %", PlotPoints::new(pts))
                    .color(pal.teal_accent)
                    .width(2.4),
            );
        });
}

fn metric_grid_row<T: std::fmt::Debug>(
    ui: &mut egui::Ui,
    label: &str,
    reading: &MetricReading<T>,
    fmt_fn: impl FnOnce(&T) -> String,
) {
    ui.label(label);
    let val_text = if let Some(val) = &reading.value
        && reading.status.has_value()
    {
        fmt_fn(val)
    } else if reading.status == FieldStatus::NotPresent {
        "Not present".to_owned()
    } else {
        "Not reported".to_owned()
    };
    ui.monospace(egui::RichText::new(val_text).strong());
    ui.end_row();
}

fn format_duration_secs(secs: u64) -> String {
    if secs == 0 {
        return "0 min".to_owned();
    }
    let hours = secs / 3600;
    let mins = (secs % 3600) / 60;
    if hours > 0 {
        format!("{hours} h {mins} min")
    } else {
        format!("{} min", mins.max(1))
    }
}
