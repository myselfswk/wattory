use crate::error::CollectorError;

/// Summary extracted from a user-selected `powercfg /batteryreport` HTML file.
/// Never runs privileged commands silently; operates strictly on user-provided HTML.
#[derive(Debug, Clone, PartialEq)]
pub struct WindowsBatteryReportSummary {
    pub design_capacity_mwh: Option<u64>,
    pub full_charge_capacity_mwh: Option<u64>,
    pub cycle_count: Option<u32>,
}

/// Parses key capacity and cycle-count fields from a Windows `battery-report.html` string.
pub fn parse_powercfg_battery_report_html(
    html: &str,
) -> Result<WindowsBatteryReportSummary, CollectorError> {
    if html.trim().is_empty() {
        return Err(CollectorError::ReportParse("empty HTML file".to_owned()));
    }

    let design_capacity_mwh = extract_mwh_after_label(html, "DESIGN CAPACITY");
    let full_charge_capacity_mwh = extract_mwh_after_label(html, "FULL CHARGE CAPACITY");
    let cycle_count = extract_uint_after_label(html, "CYCLE COUNT");

    if design_capacity_mwh.is_none() && full_charge_capacity_mwh.is_none() && cycle_count.is_none()
    {
        return Err(CollectorError::ReportParse(
            "could not locate DESIGN CAPACITY, FULL CHARGE CAPACITY, or CYCLE COUNT".to_owned(),
        ));
    }

    Ok(WindowsBatteryReportSummary {
        design_capacity_mwh,
        full_charge_capacity_mwh,
        cycle_count,
    })
}

fn extract_mwh_after_label(html: &str, label: &str) -> Option<u64> {
    let idx = html.to_ascii_uppercase().find(label)?;
    let tail = &html[idx + label.len()..];
    let window = &tail[..tail.len().min(256)];
    let stripped = strip_html_tags(window);
    let mwh_pos = stripped.to_ascii_lowercase().find("mwh")?;
    let before_mwh = &stripped[..mwh_pos];
    let digits: String = before_mwh
        .chars()
        .rev()
        .skip_while(|c| c.is_whitespace())
        .take_while(|c| c.is_ascii_digit() || *c == ',' || *c == '.')
        .collect::<Vec<_>>()
        .into_iter()
        .rev()
        .filter(|c| c.is_ascii_digit())
        .collect();
    digits.parse::<u64>().ok()
}

fn extract_uint_after_label(html: &str, label: &str) -> Option<u32> {
    let idx = html.to_ascii_uppercase().find(label)?;
    let tail = &html[idx + label.len()..];
    let window = &tail[..tail.len().min(256)];
    let stripped = strip_html_tags(window);
    for token in stripped.split_whitespace() {
        let cleaned: String = token.chars().filter(|c| c.is_ascii_digit()).collect();
        if !cleaned.is_empty()
            && let Ok(val) = cleaned.parse::<u32>()
        {
            return Some(val);
        }
    }
    None
}

fn strip_html_tags(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    let mut in_tag = false;
    for ch in input.chars() {
        match ch {
            '<' => {
                in_tag = true;
                out.push(' ');
            }
            '>' => in_tag = false,
            _ if !in_tag => out.push(ch),
            _ => {}
        }
    }
    out
}
