use crate::models::StreamFormat;

pub fn select_best_video<'a>(formats: &'a [StreamFormat], max_height: u32, preferred_codec: &str) -> Option<&'a StreamFormat> {
    let pref = preferred_codec.to_ascii_lowercase();
    formats
        .iter()
        .filter(|f| f.is_video && f.height.unwrap_or(0) <= max_height)
        .max_by_key(|f| {
            let h = f.height.unwrap_or(0) as u64;
            let fps = f.fps.unwrap_or(30) as u64;
            let hdr_bonus = if f.is_hdr { 1_000_000u64 } else { 0 };
            let codec_lower = f.codecs.to_ascii_lowercase();
            let codec_bonus = if (pref == "av1" && codec_lower.contains("av01"))
                || (pref == "vp9" && codec_lower.contains("vp9"))
                || (pref == "h264" && codec_lower.contains("avc1"))
            {
                500_000
            } else if pref == "auto" {
                if codec_lower.contains("avc1") {
                    // Highest WebView2 hardware compatibility by default
                    250_000
                } else if codec_lower.contains("vp9") {
                    200_000
                } else if codec_lower.contains("av01") {
                    150_000
                } else {
                    0
                }
            } else {
                0
            };
            (h * 10_000_000) + (fps * 10_000) + hdr_bonus + codec_bonus + (f.bitrate / 1000)
        })
}

pub fn select_best_audio<'a>(formats: &'a [StreamFormat], preferred_codec: &str) -> Option<&'a StreamFormat> {
    let pref = preferred_codec.to_ascii_lowercase();
    formats
        .iter()
        .filter(|f| f.is_audio && !f.is_video)
        .max_by_key(|f| {
            let c = f.codecs.to_ascii_lowercase();
            let codec_bonus = if (pref == "opus" && c.contains("opus"))
                || ((pref == "m4a" || pref == "aac") && c.contains("mp4a"))
            {
                100_000
            } else if c.contains("opus") {
                20_000
            } else if c.contains("mp4a") {
                15_000
            } else {
                0
            };
            codec_bonus + (f.bitrate / 1000)
        })
}

pub fn select_best_progressive(formats: &[StreamFormat], max_height: u32) -> Option<&StreamFormat> {
    formats
        .iter()
        .filter(|f| f.is_progressive && f.height.unwrap_or(0) <= max_height)
        .max_by_key(|f| (f.height.unwrap_or(0) as u64) * 1000 + (f.bitrate / 1000))
}

pub fn parse_quality_height(label: &str) -> u32 {
    let digits: String = label.chars().take_while(|c| c.is_ascii_digit()).collect();
    digits.parse::<u32>().unwrap_or(2160)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn mk(itag: u32, h: Option<u32>, fps: Option<u32>, codecs: &str, bitrate: u64, video: bool, audio: bool) -> StreamFormat {
        StreamFormat {
            itag,
            url: format!("https://example.com/{itag}"),
            mime_type: if video { "video/webm" } else { "audio/webm" }.into(),
            codecs: codecs.into(),
            quality_label: h.map(|x| format!("{x}p")).unwrap_or_default(),
            width: h.map(|x| x * 16 / 9),
            height: h,
            fps,
            bitrate,
            content_length: Some(1_000_000),
            is_video: video,
            is_audio: audio,
            is_progressive: video && audio,
            is_hdr: false,
            audio_quality: None,
        }
    }

    #[test]
    fn test_select_best_4k_and_codec() {
        let fmts = vec![
            mk(18, Some(360), Some(30), "avc1.42001E, mp4a.40.2", 500_000, true, true),
            mk(137, Some(1080), Some(30), "avc1.640028", 4_000_000, true, false),
            mk(315, Some(2160), Some(60), "vp9", 22_000_000, true, false),
            mk(401, Some(2160), Some(60), "av01.0.13M.08", 18_000_000, true, false),
            mk(251, None, None, "opus", 160_000, false, true),
            mk(140, None, None, "mp4a.40.2", 128_000, false, true),
        ];
        assert_eq!(select_best_video(&fmts, 2160, "av1").unwrap().itag, 401);
        assert_eq!(select_best_video(&fmts, 2160, "vp9").unwrap().itag, 315);
        assert_eq!(select_best_video(&fmts, 1080, "auto").unwrap().itag, 137);
        assert_eq!(select_best_audio(&fmts, "opus").unwrap().itag, 251);
        assert_eq!(select_best_audio(&fmts, "m4a").unwrap().itag, 140);
        assert_eq!(select_best_progressive(&fmts, 1080).unwrap().itag, 18);
    }
}
