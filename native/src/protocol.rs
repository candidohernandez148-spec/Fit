//! Direct FreeFit protocol: battery and version verified on WAT-101 hardware.
//! Activity decoding remains experimental; only apply to FC21.
pub fn query(kind: i32) -> Option<&'static [u8]> {
    match kind { 0 => Some(&[0x14]), 1 => Some(&[0x1f]), 2 => Some(&[0x98,0x55]), 3 => Some(&[0x9b]), 4 => Some(&[0xe4,0x53,1,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0]), _ => None }
}
pub fn describe(p: &[u8]) -> String {
    match p.first().copied() {
        Some(0x99) if p.len()>=2 && p[1]<=6 => format!("Control multimedia: {}",p[1]),
        Some(0xdd) if p.len()>=18 && p[5]>0 => gps_points(p),
        Some(0x85) if p.len()==2 => format!("Acuse clima: estado {}",p[1]),
        Some(0xe0) if p.len()>=3 => format!("Estado medición: tipo {}, valor {}",p[1],p[2]),
        Some(0xa2) if p.len()>=2 => "Evento de cámara recibido".into(),
        Some(0x98) if p.len()>=9 && p[1]==0x55 => {
            let w=u16::from_be_bytes([p[3],p[4]]);
            let h=u16::from_be_bytes([p[5],p[6]]);
            format!("Esfera: {w} × {h} px; forma {}; plataforma {}; tamaño código {}",p[2],p[7],p[8])
        }
        Some(0x9b) if p.len()>=4 && p[1..4]==[255,255,255] => "Fin de historial deportivo".into(),
        Some(0x9b) if p.len()>=19 && p[1..3]==[254,1] => {
            let duration=u32::from_be_bytes([p[4],p[5],p[6],p[7]]);
            let steps=u32::from_be_bytes([p[11],p[12],p[13],p[14]]);
            format!("Deporte en vivo: tipo {}; duración {duration} s; pulso {}; {steps} pasos; calorías(raw) {}; distancia(raw) {}",p[3],p[8],u16::from_be_bytes([p[9],p[10]]),u32::from_be_bytes([p[15],p[16],p[17],p[18]]))
        }
        Some(0x9b) if p.len()>=18 && p[1]!=254 && p[1]!=225 && p[1]!=255 && p[3]==1 => {
            let t=u32::from_be_bytes([p[4],p[5],p[6],p[7]]);
            let duration=u32::from_be_bytes([p[9],p[10],p[11],p[12]]);
            let calories=u16::from_be_bytes([p[16],p[17]]);
            format!("Sesión deportiva: epoch={t}; grupo {}; tipo {}; duración {duration} s; pulso medio {}; calorías (raw) {calories}",p[2],p[8],p[13])
        }
        Some(0xe4) if p.len()>=17 && p[1]==0x53 => format!("Esfera avanzada: {} × {} px; paquete {}; tipo {}",u16::from_be_bytes([p[13],p[14]]),u16::from_be_bytes([p[15],p[16]]),u16::from_be_bytes([p[11],p[12]]),p[10]),
        Some(0xe4) if p.len()>=7 && p[1]==0x56 && [0,4].contains(&p[3]) => format!("Esferas {}: {}",if p[4]==0 {"protegidas"} else {"eliminables"},if p[6]==0 {String::new()} else {String::from_utf8_lossy(&p[7..]).into_owned()}),
        Some(0xe4) => format!("Respuesta de esfera: {} bytes",p.len()),
        Some(0x9b) if p.len()>=7 && p[1..3]==[254,2] => format!("Deporte en vivo: ritmo(raw) {}; dato adicional {}",u16::from_be_bytes([p[3],p[4]]),u16::from_be_bytes([p[5],p[6]])),
        Some(0x9b) if p.len()>=5 && p[1]==0xe1 => format!("Pulso deportivo: grupo {}; bloque {}; muestras {}",p[2],u16::from_be_bytes([p[3],p[4]]),p[5..].iter().filter(|&&v|v!=0 && v!=255).map(|v|v.to_string()).collect::<Vec<_>>().join(",")),
        Some(0x9b) if p.len()>=16 && p[1]!=254 && p[1]!=255 && p[3]==2 => format!("Detalle deportivo: grupo {}; distancia(raw) {}; ritmo(raw) {}; GPS {}; pasos {}; intervalo pulso {}",p[2],u32::from_be_bytes([p[4],p[5],p[6],p[7]]),u16::from_be_bytes([p[8],p[9]]),p[10]==1,u32::from_be_bytes([p[11],p[12],p[13],p[14]]),p[15]),
        Some(0xf0) if p.len()>=2 => format!("Antipérdida: {}",p[1]==1),
        Some(0x53) if p.len()>=2 => format!("Buscar teléfono: {}",p[1]==1),
        Some(0x81) if p.len() >= 2 => format!("Acuse de hora: estado {}",p[1]),
        Some(0xd1) if p.len() >= 2 && p[1] <= 1 => format!("Búsqueda: {}",if p[1]==1 {"activada"} else {"desactivada"}),
        Some(0xb1) if p.len() >= 2 && p[1] <= 1 => format!("Pasos en vivo: {}",if p[1]==1 {"activados"} else {"desactivados"}),
        Some(0x83) if p.len() >= 10 => capabilities(p),
        Some(0x02) if p.len() >= 15 && p[1] == 3 => alarm_summary(p),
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
        Some(0x93) if p.len() >= 15 && p[4] <= 23 && history(0,2000+i32::from(p[1]),i32::from(p[2]),i32::from(p[3])).is_some() => {
            let steps=u32::from_be_bytes([p[5],p[6],p[7],p[8]]);
            let calories=u16::from_be_bytes([p[9],p[10]]);
            let distance=u32::from_be_bytes([p[11],p[12],p[13],p[14]]);
            format!("Actividad {:04}-{:02}-{:02} {:02}:00: {steps} pasos; calorías (raw): {calories}; distancia (raw): {distance}",2000+u16::from(p[1]),p[2],p[3],p[4])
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
            for (i,label) in [(5,"Pulso medio"),(6,"Pulso máximo"),(7,"Pulso mínimo")] { if p[i]!=0 {fields.push(format!("{label}: {} BPM",p[i]));} }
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
    #[test] fn commands() { assert_eq!(query(0), Some(&[0x14][..])); assert_eq!(query(1), Some(&[0x1f][..])); assert_eq!(query(5), None); }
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

fn capabilities(p: &[u8]) -> String {
    let mut names = Vec::new();
    for (byte, mask, name) in [(4,1,"Pulso"),(4,2,"SpO2"),(4,4,"Presión estimada"),(4,8,"ECG"),(4,16,"Glucosa"),(9,1,"Pasos"),(9,2,"Sueño"),(9,4,"Temperatura"),(9,8,"Multideporte"),(9,16,"Esferas"),(9,32,"Contactos"),(9,64,"GPS")] {
        if p[byte] & mask != 0 { names.push(name); }
    }
    if p[6]==1 { names.push("Clima"); }
    if p[8]==1 { names.push("Notificaciones"); }
    if p.get(10).is_some_and(|v| v&1!=0) { names.push("Música"); }
    if p.get(17).is_some_and(|v| v&8!=0) { names.push("Llamadas"); }
    if p.get(17).is_some_and(|v| v&2!=0) {names.push("Agua");}
    format!("Capacidades anunciadas: {}; alarmas: {}; modo dispositivo {}; modo esfera {}",names.join(", "),p[7],p[2],p.get(12).copied().unwrap_or(0))
}
fn alarm_summary(p:&[u8])->String {
    let count=usize::from(p[14]).min(5);
    let slots=[2,6,10,15,19];
    let mut out=Vec::new();
    for (i,&s) in slots.iter().take(count).enumerate() {
        if p.len()<s+4 { break; }
        out.push(format!("{}: {:02}:{:02}, control={}, repetición={}",i+1,p[s+1],p[s+2],p[s],p[s+3]));
    }
    format!("Alarmas recibidas: {}",out.join("; "))
}
// Only source-backed formats, with strict ranges. No raw arbitrary command API.
pub fn settings(kind:i32,v:&[i32])->Option<Vec<u8>> {
    match kind {
        0 if v.len()==7 && (1..=300).contains(&v[0]) && (1..=120).contains(&v[1]) && (50..=250).contains(&v[2]) && (1..=200).contains(&v[3]) && (0..=1).contains(&v[4]) && (1..=100000).contains(&v[5]) && v[6]==1 => {
            let mut p=vec![2,1];p.extend((v[0] as u16).to_be_bytes());p.extend([v[1] as u8,v[2] as u8,v[3] as u8,v[4] as u8]);p.extend((v[5] as u32).to_be_bytes());Some(p)
        }
        1 if !v.is_empty() && v.len()%4==0 && v.len()<=20 => {
            let count=v.len()/4; let mut p=vec![0; if count==5 {23} else {19}];p[0]=2;p[1]=3;p[14]=count as u8;
            for (i,x) in v.chunks_exact(4).enumerate() {
                if !(0..=1).contains(&x[0]) || !(0..=23).contains(&x[1]) || !(0..=59).contains(&x[2]) || !(0..=127).contains(&x[3]) { return None; }
                let s=[2,6,10,15,19][i];for j in 0..4 {p[s+j]=x[j] as u8;}
            } Some(p)
        }
        3 if v.len()==20 && v.iter().all(|&n| (0..=255).contains(&n)) => {let mut p=vec![2,2];p.extend(v.iter().map(|&n|n as u8));Some(p)}
        2 if v.len()==6 && (0..=1).contains(&v[0]) && (0..=23).contains(&v[1]) && (0..=59).contains(&v[2]) && (0..=23).contains(&v[3]) && (0..=59).contains(&v[4]) && (1..=255).contains(&v[5]) => Some(vec![0xb0,0,v[0] as u8,v[1] as u8,v[2] as u8,v[3] as u8,v[4] as u8,v[5] as u8]),
        _=>None
    }
}
#[cfg(test)]
#[test]
fn capability_and_settings_formats() {
    let p=[0x83,0,6,0x82,7,1,1,5,1,0xbb,0xb8,1,3,0x15,0,0,0x68,8,0,0,0,0xc0,0,0xed,1,0x80];
    let s=capabilities(&p);assert!(s.contains("Pulso") && s.contains("alarmas: 5") && !s.contains("ECG") && !s.contains("Música"));
    let a=settings(1,&[1,7,30,0,0,8,0,0,0,9,0,0,0,10,0,0,0,11,0,0]).unwrap();assert_eq!(a.len(),23);assert_eq!(a[14],5);assert_eq!(a[20],11);
    assert!(settings(1,&[1,24,0,0]).is_none());
    assert_eq!(settings(2,&[1,7,0,22,0,60]),Some(vec![0xb0,0,1,7,0,22,0,60]));
}

pub fn extra(kind:i32,v:&[i32],text:&str)->Option<Vec<u8>> {
    let bit=|x:i32| (0..=1).contains(&x);
    match kind {
        0 if v.len()==2 && (0..=2).contains(&v[0]) && bit(v[1]) => Some(vec![0x60,v[0] as u8,v[1] as u8]),
        1 if v.len()==1 && bit(v[0]) => Some(vec![0x52,v[0] as u8]),
        2 if v.len()==3 && (0..=13).contains(&v[0]) && bit(v[1]) && (0..=127).contains(&v[2]) => Some(vec![5,v[0] as u8,v[1] as u8,v[2] as u8]),
        3 if v.len()==1 && bit(v[0]) => Some(vec![0x55,if v[0]==1 {1} else {2},0,0]),
        4 if v.len()==2 && bit(v[0]) && bit(v[1]) => Some(vec![0x11,v[0] as u8,v[1] as u8,0,0]),
        5 if v.len()==1 && bit(v[0]) => Some(vec![0x70,v[0] as u8]),
        6 if v.is_empty() => Some(vec![0xe4,0x56,1,0]),
        // A short single final fragment, matching sendMessage's last-fragment format.
        7 if v.len()==1 && (0..=255).contains(&v[0]) && !text.is_empty() && text.len()<17 && text!="null" => {
            let mut p=vec![0x73,0,v[0] as u8];p.extend(text.as_bytes());Some(p)
        }
        _=>None
    }
}
#[cfg(test)]
#[test]
fn extra_packets() {
    assert_eq!(extra(0,&[2,1],""),Some(vec![0x60,2,1]));
    assert!(extra(0,&[3,1],"").is_none());
    assert_eq!(extra(1,&[0],""),Some(vec![0x52,0]));
    assert_eq!(extra(2,&[1,0,25],""),Some(vec![5,1,0,25]));
    assert_eq!(extra(2,&[1,1,5],""),Some(vec![5,1,1,5]));
    assert!(extra(2,&[1,23,25],"").is_none());
    assert_eq!(extra(3,&[0],""),Some(vec![0x55,2,0,0]));
    assert_eq!(extra(4,&[1,0],""),Some(vec![0x11,1,0,0,0]));
    assert_eq!(extra(5,&[1],""),Some(vec![0x70,1]));
    assert_eq!(extra(6,&[],""),Some(vec![0xe4,0x56,1,0]));
    assert_eq!(extra(7,&[1],"Hola"),Some(vec![0x73,0,1,72,111,108,97]));
    assert!(extra(7,&[1],"12345678901234567").is_none());
}

pub fn message_frames(kind:i32,text:&str)->Option<Vec<Vec<u8>>> {
    if !(0..=255).contains(&kind) || text.is_empty() || text=="null" || text.len()>255 {return None;}
    let bytes=text.as_bytes();
    let mut frames=Vec::new();
    for i in 0..=bytes.len()/17 {
        let mut frame=vec![0x73,i as u8,kind as u8];
        frame.extend(&bytes[i*17..bytes.len().min((i+1)*17)]);
        frames.push(frame);
    }
    Some(frames)
}
#[cfg(test)]
#[test]
fn message_fragmentation() {
    let p=message_frames(1,"12345678901234567").unwrap();
    assert_eq!(p[0].len(),20);assert_eq!(p[1],vec![0x73,1,1]);
    let p=message_frames(2,"áéíóúabcdefghijk").unwrap();
    let joined=p.iter().flat_map(|v|v[3..].iter().copied()).collect::<Vec<_>>();
    assert_eq!(joined,"áéíóúabcdefghijk".as_bytes());
    assert!(message_frames(256,"hello").is_none());
}

pub fn contact_frames(text:&str)->Option<Vec<Vec<u8>>> {
    let contacts:Vec<_>=text.lines().collect();
    if contacts.is_empty() || contacts.len()>10 {return None;}
    let mut frames=Vec::new();
    let finish=|p:&mut Vec<u8>| {p[19]=p[..19].iter().fold(0u8,|a,&b|a.wrapping_add(b));};
    for (i,line) in contacts.iter().enumerate() {
        let (name,number)=line.split_once('|')?;
        let name:Vec<u16>=name.trim().encode_utf16().collect();
        let number=number.trim();
        if name.is_empty() || name.len()>6 || number.is_empty() || number.len()>14 || !number.bytes().all(|b|b.is_ascii_digit()) {return None;}
        let id=((i+1) as u16).to_be_bytes();
        let mut p=vec![0;20];p[..5].copy_from_slice(&[0x9a,1,id[0],id[1],name.len() as u8]);
        p[5..17].fill(255);
        for (j,c) in name.iter().enumerate(){p[5+j*2..7+j*2].copy_from_slice(&c.to_be_bytes());}
        finish(&mut p);frames.push(p);
        let mut p=vec![0;20];p[..5].copy_from_slice(&[0x9a,2,id[0],id[1],number.len() as u8]);
        for (j,c) in number.bytes().enumerate(){p[5+j]=c-b'0';}
        finish(&mut p);frames.push(p);
    }
    for kind in [1,2] {let mut p=vec![0;20];p[..4].copy_from_slice(&[0x9a,kind,255,255]);finish(&mut p);frames.push(p);}
    Some(frames)
}
#[cfg(test)]
#[test]
fn contacts_and_hourly() {
    let p=contact_frames("Ana|12345").unwrap();
    assert_eq!(p.len(),4);assert_eq!(&p[0][..11],&[0x9a,1,0,1,3,0,65,0,110,0,97]);
    assert_eq!(&p[1][5..10],&[1,2,3,4,5]);
    for x in &p {assert_eq!(x[19],x[..19].iter().fold(0u8,|a,&b|a.wrapping_add(b)));}
    assert!(contact_frames("Ana|+123").is_none());
    assert!(contact_frames("abcdefg|123").is_none());
    assert!(describe(&[0x93,26,12,23,10,0,0,0,20,0,1,0,0,0,5]).contains("10:00: 20 pasos"));
}

#[cfg(test)]
#[test]
fn sport_and_dial_queries() {
    assert_eq!(query(2),Some(&[0x98,0x55][..]));
    assert_eq!(query(3),Some(&[0x9b][..]));
    assert!(describe(&[0x98,0x55,1,1,64,1,124,0,2]).contains("320 × 380"));
    assert_eq!(describe(&[0x9b,255,255,255]),"Fin de historial deportivo");
    assert!(describe(&[0x9b,0,1,1,0,0,0,1,2,0,0,0,60,80,70,90,0,3]).contains("duración 60 s"));
    assert!(describe(&[0x98,0x55]).is_empty());
}

fn gps_points(p:&[u8])->String {
    fn signed(v:u32,sign:u32,scale:f64)->f64 {
        let n=f64::from(v & (sign-1))/scale;
        if v&sign!=0 {-n} else {n}
    }
    let mut lat=signed(u32::from_be_bytes(p[10..14].try_into().unwrap()),0x80000000,600000.0);
    let mut lon=signed(u32::from_be_bytes(p[14..18].try_into().unwrap()),0x80000000,600000.0);
    let mut pts=Vec::new();
    if lat.abs()<=90.0 && lon.abs()<=180.0 {pts.push(format!("{lat:.6},{lon:.6}"));}
    for c in p[18..].chunks_exact(5).take(usize::from(p[5]).saturating_sub(1)) {
        lat+=signed(u32::from(u16::from_be_bytes([c[1],c[2]])),0x8000,1000000.0);
        lon+=signed(u32::from(u16::from_be_bytes([c[3],c[4]])),0x8000,1000000.0);
        if lat.abs()<=90.0 && lon.abs()<=180.0 {pts.push(format!("{lat:.6},{lon:.6}"));}
    }
    if pts.is_empty() {String::new()} else {format!("GPS: {}",pts.join("; "))}
}
// Reconstruct the malformed decompiler loop as fixed 148-byte frames.
// Accept only caller-selected, already device-compatible dial binary.
pub fn dial_frames(data:&[u8])->Option<Vec<u8>> {
    if data.is_empty() || data.len()>524288 {return None;}
    let count=(data.len()+139)/140;
    let mut out=Vec::with_capacity(count*148);
    for (i,c) in data.chunks(140).enumerate() {
        let mut p=[0u8;148];
        p[..4].copy_from_slice(&[0x98,if i+1==count {0x53} else {0x52},0,148]);
        p[4..4+c.len()].copy_from_slice(c);
        p[144..146].copy_from_slice(&(count as u16).to_be_bytes());
        let sum=p[..146].iter().fold(0u8,|s,&v|s.wrapping_add(v));
        p[146]=if sum&128!=0 {255} else {0};p[147]=sum;
        out.extend_from_slice(&p);
    }
    Some(out)
}
#[cfg(test)]
#[test]
fn dial_and_gps(){
    let p=dial_frames(&[1;141]).unwrap();assert_eq!(p.len(),296);
    assert_eq!(&p[..4],&[0x98,0x52,0,148]);assert_eq!(&p[148..152],&[0x98,0x53,0,148]);
    assert_eq!(&p[144..146],&[0,2]);
    assert!(dial_frames(&[]).is_none());
    let mut g=[0u8;18];g[0]=0xdd;g[5]=1;g[10..14].copy_from_slice(&12000000u32.to_be_bytes());g[14..18].copy_from_slice(&(0x80000000u32|54000000).to_be_bytes());
    assert_eq!(describe(&g),"GPS: 20.000000,-90.000000");
}

pub fn weather_jl(v:&[i32])->Option<Vec<u8>> {
    // 16 00? Original decimal 16 = 0x10. Four days; byte 3 is signed current C.
    if v.len()!=16 {return None;}
    for i in [0usize,4,7,10] {if !(0..=13).contains(&v[i]) {return None;}}
    for i in [1usize,2,3,5,6,8,9,11,12] {if !(-100..=100).contains(&v[i]) {return None;}}
    if !(0..=4).contains(&v[13]) || !(0..=9).contains(&v[14]) || !(0..=100).contains(&v[15]) {return None;}
    let mut p=vec![0x10,0];p.extend(v.iter().map(|&x|x as u8));p.extend([0,0]);Some(p)
}
pub fn rgb565(pixels:&[i32])->Vec<u8> {
    let mut out=Vec::with_capacity(pixels.len()*2);
    for &p in pixels { let p=p as u32;let r=((p>>16)&255)>>3;let g=((p>>8)&255)>>2;let b=(p&255)>>3;out.extend(((r<<11|g<<5|b) as u16).to_be_bytes()); }
    out
}
#[cfg(test)]
#[test]
fn audited_formats() {
    assert_eq!(query(4).unwrap().len(),20);
    assert_eq!(&query(4).unwrap()[..4],&[0xe4,0x53,1,0]);
    let p=weather_jl(&[1,-2,8,-3,2,7,1,6,9,2,0,4,-1,3,4,80]).unwrap();assert_eq!(p.len(),20);assert_eq!(&p[..6],&[16,0,1,254,8,253]);assert_eq!(&p[15..18],&[3,4,80]);
    assert_eq!(rgb565(&[0xff0000,0x00ff00,0x0000ff]),vec![0xf8,0,0x07,0xe0,0,0x1f]);
    assert_eq!(settings(3,&[0;20]).unwrap().len(),22);
}

pub fn message_frames_zk(kind:i32,text:&str)->Option<Vec<Vec<u8>>> {
    let mut frames=message_frames(kind,text)?;
    for frame in &mut frames {frame[0]=0x23;if frame.len()<20 {frame.push(255);}}
    Some(frames)
}
#[cfg(test)]
#[test]
fn zk_message_vectors(){
    assert_eq!(message_frames_zk(1,"Hola").unwrap(),vec![vec![35,0,1,72,111,108,97,255]]);
    let p=message_frames_zk(1,"12345678901234567").unwrap();
    assert_eq!(p[0].len(),20);assert_eq!(p[1],vec![35,1,1,255]);
}

pub fn zk_dial(data:&[u8],packet_size:usize,id:Option<&str>)->Option<Vec<u8>> {
    if data.is_empty() || data.len()>524288 || !(21..=509).contains(&packet_size) {return None;}
    let mut bin=Vec::new();
    if let Some(id)=id {
        if id.is_empty() || id.len()>15 {return None;}
        bin.resize(32,0);bin[0]=id.len() as u8;bin[1..1+id.len()].copy_from_slice(id.as_bytes());
    }
    bin.extend_from_slice(data);
    let size=packet_size-14;
    let per_group=4096usize.div_ceil(size);
    let count=bin.chunks(4096).map(|g|g.len().div_ceil(size)).sum::<usize>();
    if count>65535 {return None;}
    let sum=bin.iter().fold(0u16,|s,&b|s.wrapping_add(b as u16));
    let mut init=vec![0xe4,0x51,1,0];
    init.extend((count as u16).to_be_bytes());init.extend((bin.len() as u32).to_be_bytes());
    init.push(0);init.extend((size as u16).to_be_bytes());init.extend([0,1,0,0,0,0]);init.extend(sum.to_be_bytes());
    // Internal JNI transport: u16 length, packet, zero length at group boundary.
    let mut out=Vec::new();
    let append=|out:&mut Vec<u8>,p:&[u8]| {out.extend((p.len() as u16).to_be_bytes());out.extend(p);};
    append(&mut out,&init);out.extend([0,0]);
    let mut running=0u16;
    for (g,group) in bin.chunks(4096).enumerate(){
        for (j,chunk) in group.chunks(size).enumerate(){
            let n=g*per_group+j+1;
            running=chunk.iter().fold(running,|s,&b|s.wrapping_add(b as u16));
            let mut p=vec![0xe4,0x52,1,2];
            p.extend((n as u16).to_be_bytes());p.extend(((j*size) as u32).to_be_bytes());
            p.extend([(n*100/count) as u8,0]);p.extend(running.to_be_bytes());p.extend(chunk);
            append(&mut out,&p);
        }
        out.extend([0,0]);
    }
    Some(out)
}
#[cfg(test)]
#[test]
fn zk_dial_groups(){
    let data=vec![1;4097];let v=zk_dial(&data,240,None).unwrap();
    assert_eq!(&v[..8],&[0,21,0xe4,0x51,1,0,0,20]);
    assert_eq!(&v[8..12],&[0,0,16,1]);
    assert_eq!(&v[21..25],&[16,1,0,0]);
    let mut i=0;let mut groups=0;let mut packets=0;
    while i<v.len(){let n=u16::from_be_bytes([v[i],v[i+1]]) as usize;i+=2;if n==0{groups+=1;continue;}packets+=1;i+=n;}
    assert_eq!((groups,packets),(3,21));
    assert!(zk_dial(&[],240,None).is_none());
    assert!(zk_dial(&data,20,None).is_none());
}
