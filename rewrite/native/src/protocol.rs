//! Direct FreeFit protocol: battery and version verified on WAT-101 hardware.
//! Activity decoding remains experimental; only apply to FC21.
pub fn query(kind: i32) -> Option<&'static [u8]> {
    match kind { 0 => Some(&[0x14]), 1 => Some(&[0x1f]), _ => None }
}
pub fn describe(p: &[u8]) -> String {
    match p.first().copied() {
        Some(0x94) if p.len() >= 2 && p[1] <= 100 => format!("Batería: {}%", p[1]),
        Some(0x9f) if p.len() >= 14 => {
            let v = format!("Versión: {}.{}", p[12], p[13]);
            match p.get(14) { Some(n) => format!("{v}.{n}"), None => v }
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
