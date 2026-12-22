use std::collections::HashMap;

use regex::Regex;

/// Cipher operation parsed from YouTube's player `base.js`.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum CipherOp {
    Reverse,
    Swap(usize),
    Splice(usize),
}

/// Applies parsed cipher ops to a signature string (exact port of Android sig transform logic).
pub fn apply_cipher_ops(sig: &str, ops: &[CipherOp]) -> String {
    let mut chars: Vec<char> = sig.chars().collect();
    for op in ops {
        match *op {
            CipherOp::Reverse => chars.reverse(),
            CipherOp::Splice(n) => {
                if n < chars.len() {
                    chars.drain(0..n);
                }
            }
            CipherOp::Swap(n) => {
                if !chars.is_empty() {
                    let idx = n % chars.len();
                    chars.swap(0, idx);
                }
            }
        }
    }
    chars.into_iter().collect()
}

/// Attempts to parse signature decipher operations directly from player `base.js` source.
pub fn parse_player_cipher_ops(js: &str) -> Option<Vec<CipherOp>> {
    let entry_re = Regex::new(
        r#"([a-zA-Z0-9_$]+)=function\([a-zA-Z0-9_$]+\)\{[a-zA-Z0-9_$]+=[a-zA-Z0-9_$]+\.split\(""\);([^}]+);return [a-zA-Z0-9_$]+\.join\(""\)\}"#,
    )
    .ok()?;
    let body = entry_re.captures(js)?.get(2)?.as_str();

    let call_re = Regex::new(r#"([a-zA-Z0-9_$]+)\.([a-zA-Z0-9_$]+)\([a-zA-Z0-9_$]+,(\d+)\)"#).ok()?;
    let mut helper_name: Option<String> = None;
    let mut calls: Vec<(String, usize)> = Vec::new();
    for cap in call_re.captures_iter(body) {
        if helper_name.is_none() {
            helper_name = Some(cap.get(1)?.as_str().to_string());
        }
        let method = cap.get(2)?.as_str().to_string();
        let arg = cap.get(3)?.as_str().parse::<usize>().ok()?;
        calls.push((method, arg));
    }
    let helper = helper_name?;
    let helper_pattern = format!(r#"var {}=\{{([\s\S]*?)\}};"#, regex::escape(&helper));
    let helper_re = Regex::new(&helper_pattern).ok()?;
    let helper_body = helper_re.captures(js)?.get(1)?.as_str();

    let fn_re = Regex::new(r#"([a-zA-Z0-9_$]+):function\([^)]*\)\{([^}]*)\}"#).ok()?;
    let mut map: HashMap<String, &'static str> = HashMap::new();
    for cap in fn_re.captures_iter(helper_body) {
        let name = cap.get(1)?.as_str().to_string();
        let def = cap.get(2)?.as_str();
        if def.contains(".reverse(") {
            map.insert(name, "reverse");
        } else if def.contains(".splice(") {
            map.insert(name, "splice");
        } else if def.contains("length") {
            map.insert(name, "swap");
        }
    }

    let mut ops = Vec::new();
    for (method, arg) in calls {
        match map.get(&method).copied()? {
            "reverse" => ops.push(CipherOp::Reverse),
            "splice" => ops.push(CipherOp::Splice(arg)),
            "swap" => ops.push(CipherOp::Swap(arg)),
            _ => return None,
        }
    }
    if ops.is_empty() {
        None
    } else {
        Some(ops)
    }
}

/// Decodes a `signatureCipher` query string into `(url, sp, sig)`.
pub fn parse_signature_cipher(cipher: &str) -> Option<(String, String, String)> {
    let mut map = HashMap::new();
    for pair in cipher.split('&') {
        if let Some((k, v)) = pair.split_once('=') {
            if let Ok(decoded) = urlencoding::decode(v) {
                map.insert(k.to_string(), decoded.into_owned());
            }
        }
    }
    let url = map.remove("url")?;
    let s = map.remove("s")?;
    let sp = map.remove("sp").unwrap_or_else(|| "signature".to_string());
    Some((url, sp, s))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_apply_cipher_ops() {
        let ops = vec![CipherOp::Reverse, CipherOp::Swap(2), CipherOp::Splice(1)];
        let res = apply_cipher_ops("abcdef", &ops);
        // rev -> fedcba, swap(2) -> defcba, splice(1) -> efcba
        assert_eq!(res, "efcba");
    }

    #[test]
    fn test_parse_player_cipher_ops() {
        let sample = r#"
var Xy={ab:function(a){a.reverse()},cd:function(a,b){var c=a[0];a[0]=a[b%a.length];a[b%a.length]=c},ef:function(a,b){a.splice(0,b)}};
dec=function(a){a=a.split("");Xy.ab(a,1);Xy.cd(a,3);Xy.ef(a,2);return a.join("")};
"#;
        let ops = parse_player_cipher_ops(sample).expect("should parse");
        assert_eq!(ops, vec![CipherOp::Reverse, CipherOp::Swap(3), CipherOp::Splice(2)]);
    }
}
