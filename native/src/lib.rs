use jni::{JNIEnv, objects::{JByteArray, JObject}, sys::{jint, jstring}};
pub fn heart_rate(data: &[u8]) -> Option<u16> {
    let flags = *data.first()?;
    if flags & 1 == 0 { Some(u16::from(*data.get(1)?)) }
    else { Some(u16::from_le_bytes([*data.get(1)?, *data.get(2)?])) }
}
pub fn packet_hex(data: &[u8]) -> String {
    data.iter().map(|b| format!("{b:02X}")).collect::<Vec<_>>().join(" ")
}
#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_heartRate(env: JNIEnv, _obj: JObject, packet: JByteArray) -> jint {
    env.convert_byte_array(packet).ok().and_then(|b| heart_rate(&b)).map(i32::from).unwrap_or(-1)
}
#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_packetHex(env: JNIEnv, _obj: JObject, packet: JByteArray) -> jstring {
    env.convert_byte_array(packet).ok().and_then(|b| env.new_string(packet_hex(&b)).ok()).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn hex() { assert_eq!(packet_hex(&[0,127,255]), "00 7F FF"); assert_eq!(packet_hex(&[]), ""); }
    #[test] fn heart() { assert_eq!(heart_rate(&[0,72]), Some(72)); assert_eq!(heart_rate(&[1,44,1]), Some(300)); assert_eq!(heart_rate(&[1,44]), None); }
}

mod protocol;
#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_queryPacket(env: JNIEnv, _obj: JObject, kind: jint) -> jni::sys::jbyteArray {
    env.byte_array_from_slice(protocol::query(kind).unwrap_or(&[])).map(|a| a.into_raw()).unwrap_or(std::ptr::null_mut())
}
#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_describePacket(env: JNIEnv, _obj: JObject, packet: JByteArray) -> jstring {
    env.convert_byte_array(packet).ok().and_then(|b| env.new_string(protocol::describe(&b)).ok()).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_historyPacket(env: JNIEnv, _obj: JObject, kind: jint, year: jint, month: jint, day: jint) -> jni::sys::jbyteArray {
    let packet = protocol::history(kind, year, month, day);
    env.byte_array_from_slice(packet.as_ref().map(|p| &p[..]).unwrap_or(&[])).map(|a| a.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_controlPacket(env: JNIEnv, _obj: JObject, kind: jint, enabled: jni::sys::jboolean, epoch: jni::sys::jlong, offset: jint, format: jint, lang: jint) -> jni::sys::jbyteArray {
    let p=protocol::control(kind,enabled!=0,epoch,offset,format,lang).unwrap_or_default();
    env.byte_array_from_slice(&p).map(|a| a.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_settingsPacket(env: JNIEnv, _obj: JObject, kind:jint, values:jni::objects::JIntArray)->jni::sys::jbyteArray {
    let p=(|| {
        let n=env.get_array_length(&values).ok()? as usize;
        if n>20 {return None;}
        let mut v=vec![0;n];env.get_int_array_region(&values,0,&mut v).ok()?;
        protocol::settings(kind,&v)
    })().unwrap_or_default();
    env.byte_array_from_slice(&p).map(|a|a.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_extraPacket(mut env: JNIEnv, _obj:JObject, kind:jint, values:jni::objects::JIntArray, message:jni::objects::JString)->jni::sys::jbyteArray {
    let p=(|| {
        let n=env.get_array_length(&values).ok()? as usize;
        if n>8 {return None;}
        let mut v=vec![0;n];env.get_int_array_region(&values,0,&mut v).ok()?;
        let s:String=env.get_string(&message).ok()?.into();
        protocol::extra(kind,&v,&s)
    })().unwrap_or_default();
    env.byte_array_from_slice(&p).map(|a|a.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_messageFrames(mut env:JNIEnv,_obj:JObject,kind:jint,message:jni::objects::JString)->jni::sys::jbyteArray {
    let data=(|| {
        let s:String=env.get_string(&message).ok()?.into();
        let frames=protocol::message_frames(kind,&s)?;
        let mut out=Vec::new();
        for p in frames {out.push(p.len() as u8);out.extend(p);}
        Some(out)
    })().unwrap_or_default();
    env.byte_array_from_slice(&data).map(|a|a.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_contactFrames(mut env:JNIEnv,_obj:JObject,contacts:jni::objects::JString)->jni::sys::jbyteArray {
    let data=(|| {
        let s:String=env.get_string(&contacts).ok()?.into();
        let frames=protocol::contact_frames(&s)?;
        let mut out=Vec::new();
        for p in frames {out.push(p.len() as u8);out.extend(p);}
        Some(out)
    })().unwrap_or_default();
    env.byte_array_from_slice(&data).map(|a|a.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_dialFrames(env:JNIEnv,_obj:JObject,data:JByteArray)->jni::sys::jbyteArray {
    let p=env.convert_byte_array(data).ok().and_then(|v|protocol::dial_frames(&v)).unwrap_or_default();
    env.byte_array_from_slice(&p).map(|a|a.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_weatherJl(env:JNIEnv,_obj:JObject,values:jni::objects::JIntArray)->jni::sys::jbyteArray {
    let p=(||{let n=env.get_array_length(&values).ok()?;if n!=16{return None;}let mut v=[0;16];env.get_int_array_region(&values,0,&mut v).ok()?;protocol::weather_jl(&v)})().unwrap_or_default();
    env.byte_array_from_slice(&p).map(|a|a.into_raw()).unwrap_or(std::ptr::null_mut())
}
#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_rgb565(env:JNIEnv,_obj:JObject,values:jni::objects::JIntArray)->jni::sys::jbyteArray {
    let p=(||{let n=env.get_array_length(&values).ok()? as usize;if n==0||n>262144{return None;}let mut v=vec![0;n];env.get_int_array_region(&values,0,&mut v).ok()?;Some(protocol::rgb565(&v))})().unwrap_or_default();
    env.byte_array_from_slice(&p).map(|a|a.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_messageFramesZk(mut env:JNIEnv,_obj:JObject,kind:jint,message:jni::objects::JString)->jni::sys::jbyteArray {
    let data=(|| {
        let s:String=env.get_string(&message).ok()?.into();
        let frames=protocol::message_frames_zk(kind,&s)?;
        let mut out=Vec::new();
        for p in frames {out.push(p.len() as u8);out.extend(p);}
        Some(out)
    })().unwrap_or_default();
    env.byte_array_from_slice(&data).map(|a|a.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_zkDial(mut env:JNIEnv,_obj:JObject,data:jni::objects::JByteArray,size:jint,id:jni::objects::JString)->jni::sys::jbyteArray {
    let out=(||{let v=env.convert_byte_array(data).ok()?;let s:String=env.get_string(&id).ok()?.into();protocol::zk_dial(&v,usize::try_from(size).ok()?,if s.is_empty(){None}else{Some(&s)})})().unwrap_or_default();
    env.byte_array_from_slice(&out).map(|a|a.into_raw()).unwrap_or(std::ptr::null_mut())
}
