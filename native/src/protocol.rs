//! Direct FreeFit protocol: battery and version verified on WAT-101 hardware.
//! Activity decoding remains experimental; only apply to FC21.
pub fn query(kind: i32) -> Option<&'static [u8]> {
    match kind { 0 => Some(&[0x14]), 1 => Some(&[0x1f]), _ => None }
}
pub fn describe(p: &[u8]) -> String {
    match p.first().copied() {
        Some(0x81) if p.len() >= 2 => format!("Acuse de hora: estado {}",p[1]),
        Some(0xd1) if p.len() >= 2 && p[1] <= 1 => format!("Búsqueda: {}",if p[1]==1 {"activada"} else {"desactivada"}),
        Some(0xb1) if p.len() >= 2 && p[1] <= 1 => format!("Pasos en vivo: {}",if p[1]==1 {"activados"} else {"desactivados"}),
        Some(0x83) => format!("Capacidades: {} bytes; mapa de campos pendiente",p.len()),
        Some(0x02) if p.len() >= 2 => format!("Configuración recibida: subtipo {:02X}; {} bytes",p[1],p.len()),
        Some(0x94) if p.len() >= 2 && p[1] <= 100 => format!("Batería: {}%", p[1]),
        Some(0x9f) if p.len() >= 14 => {
            let v = format!("Versión: {}.{}", p[12], p[13]);
            match p.get(14) { Some(n) => format!("{v}.{n}"), None => v }
        }
        Some(0x93) if p.len() >= 15 && p[4] == 255 => {
            let steps = u32::from_be_bytes([p[5],p[6],p[7],p[8]]);
            let calories = u16::from_be_bytes([p[9],p[10]]);
            let distance = u32::from_be_bytes([p[11],p[12],p[13],p[14]]);
            format!("Total diario {:04}-{:02}-{:02}: {steps} pasos; calorías (raw): {calories}; distancia (raw): {distance}",2000+u16::from(p[1]),p[2],p[3])
        }
        Some(0x95) if p.len() >= 15 && p[1..3] == [255,255] => "Fin de historial de sueño".into(),
        Some(0x96) if p.len() >= 19 && p[1..3] == [255,255] => "Fin de historial de salud".into(),
        Some(0x95) if p.len() >= 15 => {
            [3usize,9].iter().filter_map(|&i| {
                let t = u32::from_be_bytes(p[i..i+4].try_into().ok()?);
                (t > 0 && p[i+4] > 0).then(|| format!("Sueño: epoch={t}; duración(raw)={}; tipo={}",p[i+4],p[i+5]))
            }).collect::<Vec<_>>().join("\n")
        }
        Some(0x96) if p.len() >= 19 => {
            [3usize,11].iter().filter_map(|&i| {
                let t = u32::from_be_bytes(p[i..i+4].try_into().ok()?);
                (t > 0 && p[i+4..i+8].iter().any(|&v| v != 0)).then(|| format!("Salud: epoch={t}; pulso={}; presión estimada={}/{}; SpO2={}",p[i+4],p[i+5],p[i+6],p[i+7]))
            }).collect::<Vec<_>>().join("\n")
        }
        Some(0xe1) if p.len() >= 8 => {
            let mut fields = Vec::new();
            if p[1] != 0 { fields.push(format!("Pulso del reloj: {} BPM",p[1])); }
            if p[2] != 0 && p[3] != 0 { fields.push(format!("Presión estimada por reloj: {}/{}",p[2],p[3])); }
            if (1..=100).contains(&p[4]) { fields.push(format!("SpO2 del reloj: {}%",p[4])); }
            if fields.is_empty() { "Sin medición disponible".into() } else { fields.join("; ") }
        }
        Some(0xb2 | 0xb3) if p.len() >= 12 && p[1] == 1 => {
            let steps = u32::from_be_bytes([p[2],p[3],p[4],p[5]]);
            let calories = u16::from_be_bytes([p[6],p[7]]);
            let distance = u32::from_be_bytes([p[8],p[9],p[10],p[11]]);
            format!("Pasos: {steps}; calorías (raw): {calories}; distancia (raw): {distance}")
        }
        _ => String::new()
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn wat101_hardware_responses() {
        assert_eq!(describe(&[0x94, 0x07]), "Batería: 7%");
        assert_eq!(describe(&[0x9f, 0x30, 0x35, 0x2d, 0x32, 0x39, 0x2d, 0x31, 0x39, 0x2d, 0x32, 0x38, 0x01, 0x0a]), "Versión: 1.10");
    }
    #[test] fn commands() { assert_eq!(query(0), Some(&[0x14][..])); assert_eq!(query(1), Some(&[0x1f][..])); assert_eq!(query(2), None); }
    #[test] fn battery() { assert_eq!(describe(&[0x94,75]), "Batería: 75%"); assert!(describe(&[0x94]).is_empty()); assert!(describe(&[0x94,255]).is_empty()); }
    #[test] fn version() { let mut p = [0;15]; p[0]=0x9f; p[12]=1; p[13]=10; assert_eq!(describe(&p[..14]), "Versión: 1.10"); assert!(describe(&p[..13]).is_empty()); }
    #[test] fn activity() { assert_eq!(describe(&[0xb3,1,0,0,0,10,0,2,0,0,0,8]), "Pasos: 10; calorías (raw): 2; distancia (raw): 8"); assert!(describe(&[0xb2,1]).is_empty()); }
}

pub fn history(kind: i32, year: i32, month: i32, day: i32) -> Option<[u8;4]> {
    let cmd = match kind { 0 => 0x13, 1 => 0x15, 2 => 0x16, _ => return None };
    if !(2000..=2255).contains(&year) || !(1..=12).contains(&month) { return None; }
    let leap = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0);
    let max = match month { 2 => if leap {29} else {28}, 4|6|9|11 => 30, _ => 31 };
    if !(1..=max).contains(&day) { return None; }
    Some([cmd, (year-2000) as u8, month as u8, day as u8])
}
#[cfg(test)]
#[test]
fn history_dates() {
    assert_eq!(history(0,2026,12,23),Some([0x13,26,12,23]));
    assert_eq!(history(1,2024,2,29),Some([0x15,24,2,29]));
    assert_eq!(history(2,2026,2,29),None);
    assert_eq!(history(3,2026,12,23),None);
}

#[cfg(test)]
#[test]
fn daily_and_end_markers() {
    assert_eq!(describe(&[0x93,26,12,23,255,0,0,0,0,0,0,0,0,0,0]),"Total diario 2026-12-23: 0 pasos; calorías (raw): 0; distancia (raw): 0");
    let mut sleep = [0;15]; sleep[..3].copy_from_slice(&[0x95,255,255]);
    assert_eq!(describe(&sleep),"Fin de historial de sueño");
    let mut health = [0;19]; health[..3].copy_from_slice(&[0x96,255,255]);
    assert_eq!(describe(&health),"Fin de historial de salud");
    assert_eq!(describe(&[0xe1,72,0,0,0,0,0,0]),"Pulso del reloj: 72 BPM");
    assert_eq!(describe(&[0xe1,0,0,0,0,0,0,0]),"Sin medición disponible");
    assert!(describe(&[0xe1,72]).is_empty());
}

pub fn control(kind:i32, enabled:bool, epoch:i64, offset:i32, format:i32, lang:i32) -> Option<Vec<u8>> {
    match kind {
        0 => Some(vec![3,0]),
        1 => Some(vec![0x51, enabled as u8]),
        2 => Some(vec![0x31, enabled as u8]),
        3 if (0..=i64::from(u32::MAX)).contains(&epoch) && (-50400..=50400).contains(&offset) && (1..=2).contains(&format) && [0,2].contains(&lang) => {
            let mut p=vec![1]; p.extend((epoch as u32).to_be_bytes()); p.extend(offset.to_be_bytes()); p.extend([format as u8,lang as u8,0]); Some(p)
        }
        _=>None
    }
}
#[cfg(test)]
#[test]
fn control_formats() {
    assert_eq!(control(0,false,0,0,1,2),Some(vec![3,0]));
    assert_eq!(control(1,true,0,0,1,2),Some(vec![0x51,1]));
    assert_eq!(control(2,false,0,0,1,2),Some(vec![0x31,0]));
    assert_eq!(control(3,true,1,-18000,1,2),Some(vec![1,0,0,0,1,255,255,185,176,1,2,0]));
    assert!(control(3,true,-1,0,1,2).is_none());
}
#[cfg(test)]
#[test]
fn history_records() {
    assert!(describe(&[0x95,0,1,0,0,0,1,5,2,0,0,0,2,6,3]).contains("duración(raw)=5"));
    assert!(describe(&[0x96,0,1,0,0,0,1,70,110,75,98,0,0,0,2,71,0,0,99]).contains("pulso=71"));
}

#[cfg(test)]
#[test]
fn acknowledgements() {
    assert_eq!(describe(&[0x81,0]),"Acuse de hora: estado 0");
    assert_eq!(describe(&[0xd1,1]),"Búsqueda: activada");
    assert_eq!(describe(&[0xb1,0]),"Pasos en vivo: desactivados");
    assert!(describe(&[0xd1]).is_empty());
}
