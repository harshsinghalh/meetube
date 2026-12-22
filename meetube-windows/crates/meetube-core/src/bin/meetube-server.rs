use std::path::PathBuf;
use std::sync::Arc;

use meetube_core::AppContext;

#[tokio::main]
async fn main() -> anyhow::Result<()> {
    tracing_subscriber::fmt()
        .with_env_filter(
            tracing_subscriber::EnvFilter::try_from_default_env()
                .unwrap_or_else(|_| "meetube_core=info".into()),
        )
        .init();

    let port: u16 = std::env::var("MEETUBE_PORT")
        .ok()
        .and_then(|v| v.parse().ok())
        .unwrap_or(17890);

    let ctx = if let Ok(custom_db) = std::env::var("MEETUBE_DB_PATH") {
        Arc::new(AppContext::initialize_at(PathBuf::from(custom_db))?)
    } else {
        Arc::new(AppContext::initialize_default()?)
    };

    let handle = meetube_core::proxy::start_server(ctx, port).await?;
    println!("MEETUBE_SERVER_READY={}", handle.base_url);
    tokio::signal::ctrl_c().await?;
    Ok(())
}
