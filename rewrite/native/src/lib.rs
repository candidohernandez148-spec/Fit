use jni::{JNIEnv, objects::{JByteArray, JObject}, sys::jint};

/// Bluetooth SIG Heart Rate Measurement: extract BPM from 8/16-bit value.
pub fn heart_rate(data: &[u8]) -> Option<u16> {
    let flags = *data.first()?;
    if flags & 1 == 0 {
        Some(u16::from(*data.get(1)?))
    } else {
        Some(u16::from_le_bytes([*data.get(1)?, *data.get(2)?]))
    }
}

#[no_mangle]
pub extern "system" fn Java_org_fit_rewrite_NativeCore_heartRate(
    env: JNIEnv, _obj: JObject, packet: JByteArray
) -> jint {
    env.convert_byte_array(packet).ok()
        .and_then(|bytes| heart_rate(&bytes))
        .map(i32::from).unwrap_or(-1)
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn eight_bit() { assert_eq!(heart_rate(&[0, 72]), Some(72)); }
    #[test] fn sixteen_bit() { assert_eq!(heart_rate(&[1, 44, 1]), Some(300)); }
    #[test] fn truncated() {
        for input in [&[][..], &[0][..], &[1, 44][..]] {
            assert_eq!(heart_rate(input), None);
        }
    }
}
