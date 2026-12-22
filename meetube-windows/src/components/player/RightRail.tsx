import React, { useEffect, useState } from 'react';
import { api } from '../../api/client';
import type { CaptionTrack, Chapter, CommentItem, LyricsData, TranscriptCue, VideoCard as VideoCardType } from '../../types';
import { formatDuration } from '../../utils/format';
import { VideoCard } from '../common/VideoCard';

interface Props {
  title: string;
  author: string;
  durationSec: number;
  videoId: string;
  related: VideoCardType[];
  comments: CommentItem[];
  chapters: Chapter[];
  captions: CaptionTrack[];
  currentTime: number;
  onSeek: (sec: number) => void;
}

type TabId = 'upnext' | 'comments' | 'chapters' | 'transcript' | 'lyrics';

export const RightRail: React.FC<Props> = ({
  title,
  author,
  durationSec,
  videoId,
  related,
  comments,
  chapters,
  captions,
  currentTime,
  onSeek,
}) => {
  const [tab, setTab] = useState<TabId>('upnext');
  const [timedOnly, setTimedOnly] = useState(false);
  const [cues, setCues] = useState<TranscriptCue[]>([]);
  const [lyrics, setLyrics] = useState<LyricsData | null>(null);

  useEffect(() => {
    if (tab === 'transcript' && captions.length > 0 && cues.length === 0) {
      api.transcript(captions[0].baseUrl).then(setCues).catch(() => setCues([]));
    }
    if (tab === 'lyrics' && !lyrics && title) {
      api.lyrics(title, author, durationSec, videoId).then(setLyrics).catch(() => setLyrics(null));
    }
  }, [tab, captions, cues.length, lyrics, title, author, durationSec, videoId]);

  useEffect(() => {
    setCues([]);
    setLyrics(null);
  }, [videoId]);

  const filteredComments = timedOnly ? comments.filter((c) => c.timestampSec !== null && c.timestampSec !== undefined) : comments;

  return (
    <aside className="right-rail glass">
      <div className="rail-tabs">
        <button className={`rail-tab ${tab === 'upnext' ? 'active' : ''}`} onClick={() => setTab('upnext')}>
          Up next
        </button>
        <button className={`rail-tab ${tab === 'comments' ? 'active' : ''}`} onClick={() => setTab('comments')}>
          Comments ({comments.length})
        </button>
        {chapters.length > 0 && (
          <button className={`rail-tab ${tab === 'chapters' ? 'active' : ''}`} onClick={() => setTab('chapters')}>
            Chapters
          </button>
        )}
        <button className={`rail-tab ${tab === 'transcript' ? 'active' : ''}`} onClick={() => setTab('transcript')}>
          Transcript
        </button>
        <button className={`rail-tab ${tab === 'lyrics' ? 'active' : ''}`} onClick={() => setTab('lyrics')}>
          Lyrics
        </button>
      </div>

      <div style={{ flex: 1, overflowY: 'auto', padding: 10, display: 'flex', flexDirection: 'column', gap: 8 }}>
        {tab === 'upnext' &&
          related.map((v) => <VideoCard key={v.videoId} video={v} compact />)}

        {tab === 'comments' && (
          <>
            <div style={{ display: 'flex', gap: 6, marginBottom: 4 }}>
              <button className={`glass-pill ${!timedOnly ? 'active' : ''}`} style={{ padding: '4px 10px', fontSize: 12 }} onClick={() => setTimedOnly(false)}>
                Top
              </button>
              <button className={`glass-pill ${timedOnly ? 'active' : ''}`} style={{ padding: '4px 10px', fontSize: 12 }} onClick={() => setTimedOnly(true)}>
                Timed
              </button>
            </div>
            {filteredComments.length === 0 && (
              <div style={{ padding: 18, color: 'var(--mt-fg-secondary)', fontSize: 13 }}>
                No comments available for this filter.
              </div>
            )}
            {filteredComments.map((c) => (
              <div key={c.id || c.text.slice(0, 20)} className="glass-soft" style={{ padding: 11, borderRadius: 14 }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 12, marginBottom: 4 }}>
                  <span style={{ fontWeight: 700, color: c.isCreator ? 'var(--mt-accent)' : 'var(--mt-fg)' }}>
                    {c.author}
                  </span>
                  <span style={{ color: 'var(--mt-fg-muted)' }}>{c.publishedText}</span>
                </div>
                <div style={{ fontSize: 13, lineHeight: 1.4, whiteSpace: 'pre-wrap' }}>{c.text}</div>
                <div style={{ display: 'flex', gap: 10, marginTop: 6, fontSize: 11.5, color: 'var(--mt-fg-secondary)' }}>
                  <span>👍 {c.likeCountText || '0'}</span>
                  {c.timestampSec !== null && c.timestampSec !== undefined && (
                    <button
                      style={{ color: 'var(--mt-link)', fontWeight: 600 }}
                      onClick={() => onSeek(c.timestampSec!)}
                    >
                      Jump to {formatDuration(c.timestampSec)}
                    </button>
                  )}
                </div>
              </div>
            ))}
          </>
        )}

        {tab === 'chapters' &&
          chapters.map((ch) => (
            <button
              key={`${ch.startSec}_${ch.title}`}
              className="glass-soft"
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: 10,
                padding: 10,
                borderRadius: 12,
                textAlign: 'left',
              }}
              onClick={() => onSeek(ch.startSec)}
            >
              <span className="glass-pill tabular" style={{ padding: '3px 8px', fontSize: 11.5, color: 'var(--mt-link)' }}>
                {formatDuration(ch.startSec)}
              </span>
              <span style={{ fontSize: 13, fontWeight: 500 }}>{ch.title}</span>
            </button>
          ))}

        {tab === 'transcript' && (
          <>
            {cues.length === 0 && (
              <div style={{ padding: 18, color: 'var(--mt-fg-secondary)', fontSize: 13 }}>
                No caption track loaded for this video.
              </div>
            )}
            {cues.map((c, idx) => {
              const active = currentTime >= c.startSec && currentTime <= c.endSec;
              return (
                <button
                  key={`${idx}_${c.startSec}`}
                  onClick={() => onSeek(c.startSec)}
                  style={{
                    display: 'flex',
                    gap: 10,
                    padding: '7px 9px',
                    borderRadius: 10,
                    textAlign: 'left',
                    background: active ? 'var(--mt-glass-selected)' : 'transparent',
                    fontSize: 13,
                  }}
                >
                  <span className="tabular" style={{ color: 'var(--mt-link)', fontSize: 11.5, minWidth: 42 }}>
                    {formatDuration(c.startSec)}
                  </span>
                  <span style={{ opacity: active ? 1 : 0.78 }}>{c.text}</span>
                </button>
              );
            })}
          </>
        )}

        {tab === 'lyrics' && (
          <>
            {!lyrics && (
              <div style={{ padding: 18, color: 'var(--mt-fg-secondary)', fontSize: 13 }}>
                No synced lyrics found for this video.
              </div>
            )}
            {lyrics?.lines.map((l, i) => {
              const active = currentTime * 1000 >= l.startMs && currentTime * 1000 < l.endMs;
              return (
                <button
                  key={`${i}_${l.startMs}`}
                  onClick={() => onSeek(l.startMs / 1000)}
                  style={{
                    textAlign: 'left',
                    padding: '6px 8px',
                    borderRadius: 10,
                    fontWeight: active ? 700 : 500,
                    fontSize: active ? 15 : 13.5,
                    color: active ? 'var(--mt-fg)' : 'var(--mt-fg-secondary)',
                    background: active ? 'var(--mt-glass-selected)' : 'transparent',
                  }}
                >
                  {l.text}
                </button>
              );
            })}
          </>
        )}
      </div>
    </aside>
  );
};
