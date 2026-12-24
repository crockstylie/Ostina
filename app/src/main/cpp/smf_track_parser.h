#pragma once

#include <algorithm>
#include <array>
#include <cstdint>
#include <cstring>
#include <string>
#include <vector>

#include "third_party/tml.h"

namespace ostinati {

static constexpr int kMaxVirtualTracks = 64;
static constexpr uint8_t kSmfMetaTimeSignature = 0x58u;

struct SmfEvent {
    double timeMs = 0.0;
    uint32_t tick = 0;
    int16_t rawTrack = 0;
    int16_t musicalTrack = -1;     // 0-based sequential index (0..63), -1 = meta/tempo-only track
    uint8_t origChannel = 0;       // 0..15
    uint8_t type = 0;              // TML_NOTE_ON, TML_NOTE_OFF, ..., TML_SET_TEMPO
    uint8_t data1 = 0;             // key / control / program
    uint8_t data2 = 0;             // velocity / control_value
    uint16_t pitchBend = 8192;
    uint32_t tempoUsPerQuarter = 500000;
};

struct SmfParsedSong {
    std::vector<SmfEvent> events;
    std::array<bool, kMaxVirtualTracks> trackIsDrum{};
    std::array<std::string, kMaxVirtualTracks> trackNames{};
    int32_t musicalTrackCount = 0;
    int64_t durationMs = 0;
    int64_t durationTicks = 0;
    uint16_t division = 480;
    uint16_t format = 0;
};

namespace smf_detail {

inline uint16_t readBe16(const uint8_t* p) noexcept {
    return static_cast<uint16_t>((static_cast<uint16_t>(p[0]) << 8) | p[1]);
}

inline uint32_t readBe32(const uint8_t* p) noexcept {
    return (static_cast<uint32_t>(p[0]) << 24) |
           (static_cast<uint32_t>(p[1]) << 16) |
           (static_cast<uint32_t>(p[2]) << 8) |
           static_cast<uint32_t>(p[3]);
}

inline bool readVlq(const uint8_t*& cur, const uint8_t* end, uint32_t& out) noexcept {
    uint32_t val = 0;
    for (int i = 0; i < 4; ++i) {
        if (cur >= end) return false;
        const uint8_t b = *cur++;
        val = (val << 7) | (b & 0x7Fu);
        if ((b & 0x80u) == 0) {
            out = val;
            return true;
        }
    }
    return false;
}

/**
 * Copie une chaîne UTF-8 depuis un méta-événement SMF `TRACK_NAME` (`0x03`) en conservant
 * les séquences multioctets UTF-8 valides (accents, `♭`, `♯`, etc.) et en filtrant
 * uniquement les caractères de contrôle ASCII et octets invalides.
 */
inline void appendValidUtf8TrackName(const uint8_t* src, uint32_t len, std::string& out) {
    constexpr uint32_t kMaxBytes = 128u;
    const uint32_t limit = std::min<uint32_t>(len, kMaxBytes);
    out.clear();
    out.reserve(limit);
    uint32_t i = 0;
    while (i < limit) {
        const uint8_t b0 = src[i];
        if (b0 < 0x80u) {
            if (b0 >= 0x20u && b0 != 0x7Fu) {
                out.push_back(static_cast<char>(b0));
            }
            ++i;
        } else if ((b0 & 0xE0u) == 0xC0u && b0 >= 0xC2u && i + 1 < limit) {
            const uint8_t b1 = src[i + 1];
            if ((b1 & 0xC0u) == 0x80u) {
                out.push_back(static_cast<char>(b0));
                out.push_back(static_cast<char>(b1));
                i += 2;
            } else {
                ++i;
            }
        } else if ((b0 & 0xF0u) == 0xE0u && i + 2 < limit) {
            const uint8_t b1 = src[i + 1];
            const uint8_t b2 = src[i + 2];
            if ((b1 & 0xC0u) == 0x80u && (b2 & 0xC0u) == 0x80u) {
                out.push_back(static_cast<char>(b0));
                out.push_back(static_cast<char>(b1));
                out.push_back(static_cast<char>(b2));
                i += 3;
            } else {
                ++i;
            }
        } else if ((b0 & 0xF8u) == 0xF0u && b0 <= 0xF4u && i + 3 < limit) {
            const uint8_t b1 = src[i + 1];
            const uint8_t b2 = src[i + 2];
            const uint8_t b3 = src[i + 3];
            if ((b1 & 0xC0u) == 0x80u && (b2 & 0xC0u) == 0x80u && (b3 & 0xC0u) == 0x80u) {
                out.push_back(static_cast<char>(b0));
                out.push_back(static_cast<char>(b1));
                out.push_back(static_cast<char>(b2));
                out.push_back(static_cast<char>(b3));
                i += 4;
            } else {
                ++i;
            }
        } else {
            ++i;
        }
    }
    const size_t first = out.find_first_not_of(' ');
    if (first == std::string::npos) {
        out.clear();
    } else {
        const size_t last = out.find_last_not_of(' ');
        out = out.substr(first, last - first + 1);
    }
}

}  // namespace smf_detail

/**
 * Parseur SMF Type 0 / Type 1 léger et déterministe conservant l'indice de piste `MTrk`.
 *
 * - SMF Type 1 (`numTracks > 1`) : les pistes sans note (ex. `MTrk 0` conducteur/tempo)
 *   reçoivent `musicalTrack = -1` pour ne jamais créer de piste fantôme dans le Mixer Lot 2.
 *   Chaque piste musicale reçoit un indice 0-based séquentiel `0 .. musicalTrackCount - 1`.
 * - SMF Type 0 (`numTracks == 1`) : chaque canal MIDI portant des notes est mappé vers un
 *   indice 0-based séquentiel `0 .. musicalTrackCount - 1`.
 */
inline bool parseSmfPreserveTracks(const uint8_t* data, int size, SmfParsedSong& out) {
    out = SmfParsedSong{};
    out.trackIsDrum.fill(false);

    if (data == nullptr || size < 14) return false;
    if (std::memcmp(data, "MThd", 4) != 0) return false;
    const uint32_t headerLen = smf_detail::readBe32(data + 4);
    if (headerLen < 6 || 8 + headerLen > static_cast<uint32_t>(size)) return false;

    const uint16_t format = smf_detail::readBe16(data + 8);
    const uint16_t numTracks = smf_detail::readBe16(data + 10);
    const uint16_t rawDivision = smf_detail::readBe16(data + 12);
    if (format > 2 || numTracks == 0 || (rawDivision & 0x8000u) != 0 || rawDivision == 0) {
        return false;
    }

    out.format = format;
    out.division = rawDivision;

    std::vector<SmfEvent> rawEvents;
    std::vector<bool> rawTrackHasNotes(numTracks, false);
    std::vector<bool> rawTrackHasName(numTracks, false);
    std::vector<bool> rawTrackHasProgram(numTracks, false);
    std::vector<int> rawTrackDrumNotes(numTracks, 0);
    std::vector<int> rawTrackTotalNotes(numTracks, 0);
    std::vector<std::string> rawTrackNames(numTracks);
    std::array<bool, 16> smf0ChannelHasNotes{};
    smf0ChannelHasNotes.fill(false);

    size_t offset = 8 + headerLen;
    for (uint16_t t = 0; t < numTracks; ++t) {
        if (offset + 8 > static_cast<size_t>(size)) break;
        if (std::memcmp(data + offset, "MTrk", 4) != 0) break;
        const uint32_t trackLen = smf_detail::readBe32(data + offset + 4);
        offset += 8;
        if (offset + trackLen > static_cast<size_t>(size)) break;

        const uint8_t* cur = data + offset;
        const uint8_t* end = cur + trackLen;
        offset += trackLen;

        uint32_t absTick = 0;
        uint8_t runningStatus = 0;

        while (cur < end) {
            uint32_t delta = 0;
            if (!smf_detail::readVlq(cur, end, delta)) break;
            if (delta < 0x100000u) {
                absTick += delta;
            }
            if (cur >= end) break;

            uint8_t status = *cur;
            if ((status & 0x80u) != 0) {
                ++cur;
                if (status < 0xF0u) {
                    runningStatus = status;
                }
            } else {
                if ((runningStatus & 0x80u) == 0) break;
                status = runningStatus;
            }

            if (status == 0xF0u || status == 0xF7u) {
                uint32_t len = 0;
                if (!smf_detail::readVlq(cur, end, len) || cur + len > end) break;
                cur += len;
                continue;
            }

            if (status == 0xFFu) {
                if (cur >= end) break;
                const uint8_t metaType = *cur++;
                uint32_t len = 0;
                if (!smf_detail::readVlq(cur, end, len) || cur + len > end) break;
                if (metaType == 0x2Fu) {
                    break;  // End of track
                }
                if (metaType == 0x03u && len > 0 && rawTrackNames[t].empty()) {
                    smf_detail::appendValidUtf8TrackName(cur, len, rawTrackNames[t]);
                    if (!rawTrackNames[t].empty()) {
                        rawTrackHasName[t] = true;
                    }
                } else if (metaType == kSmfMetaTimeSignature && len >= 2) {
                    SmfEvent ev;
                    ev.tick = absTick;
                    ev.rawTrack = static_cast<int16_t>(t);
                    ev.musicalTrack = -1;
                    ev.type = kSmfMetaTimeSignature;
                    const uint8_t num = std::clamp<uint8_t>(cur[0], 1u, 32u);
                    const uint8_t denomPow = std::min<uint8_t>(cur[1], 5u);
                    ev.data1 = num;
                    ev.data2 = static_cast<uint8_t>(1u << denomPow);
                    rawEvents.push_back(ev);
                } else if (metaType == TML_SET_TEMPO && len == 3) {
                    SmfEvent ev;
                    ev.tick = absTick;
                    ev.rawTrack = static_cast<int16_t>(t);
                    ev.musicalTrack = -1;
                    ev.type = TML_SET_TEMPO;
                    ev.tempoUsPerQuarter =
                        (static_cast<uint32_t>(cur[0]) << 16) |
                        (static_cast<uint32_t>(cur[1]) << 8) |
                        static_cast<uint32_t>(cur[2]);
                    if (ev.tempoUsPerQuarter > 0) {
                        rawEvents.push_back(ev);
                    }
                }
                cur += len;
                continue;
            }

            const uint8_t msgType = status & 0xF0u;
            const uint8_t channel = status & 0x0Fu;
            SmfEvent ev;
            ev.tick = absTick;
            ev.rawTrack = static_cast<int16_t>(t);
            ev.origChannel = channel;
            ev.type = msgType;

            if (cur >= end) break;
            const uint8_t d1 = *cur++ & 0x7Fu;
            ev.data1 = d1;

            switch (msgType) {
                case TML_NOTE_OFF:
                case TML_NOTE_ON:
                case TML_KEY_PRESSURE:
                case TML_CONTROL_CHANGE: {
                    if (cur >= end) { cur = end; break; }
                    const uint8_t d2 = *cur++ & 0x7Fu;
                    ev.data2 = d2;
                    if (msgType == TML_NOTE_ON && d2 > 0) {
                        rawTrackHasNotes[t] = true;
                        rawTrackTotalNotes[t]++;
                        if (channel == 9) rawTrackDrumNotes[t]++;
                        if (numTracks == 1) smf0ChannelHasNotes[channel] = true;
                    }
                    rawEvents.push_back(ev);
                    break;
                }
                case TML_PITCH_BEND: {
                    if (cur >= end) { cur = end; break; }
                    const uint8_t msb = *cur++ & 0x7Fu;
                    ev.pitchBend = static_cast<uint16_t>((static_cast<uint16_t>(msb) << 7) | d1);
                    rawEvents.push_back(ev);
                    break;
                }
                case TML_PROGRAM_CHANGE:
                    rawTrackHasProgram[t] = true;
                    rawEvents.push_back(ev);
                    break;
                case TML_CHANNEL_PRESSURE:
                    rawEvents.push_back(ev);
                    break;
                default:
                    break;
            }
        }
    }

    if (rawEvents.empty()) {
        return true;
    }

    // Build 0-based sequential musicalTrack map (Lot 10.1):
    // In SMF Type 1, keep every instrument MTrk (t >= 1) carrying notes OR TRACK_NAME OR PROGRAM_CHANGE.
    // Ignore only meta/tempo-only MTrk 0 (unless it actually carries notes).
    std::vector<int16_t> rawToMusical(numTracks, -1);
    std::array<int16_t, 16> smf0ChanToMusical{};
    smf0ChanToMusical.fill(-1);
    int32_t nextMusicalTrack = 0;

    if (numTracks > 1) {
        for (uint16_t t = 0; t < numTracks; ++t) {
            const bool isInstrumentTrack =
                rawTrackHasNotes[t] ||
                (t >= 1 && (rawTrackHasName[t] || rawTrackHasProgram[t]));
            if (!isInstrumentTrack) {
                rawToMusical[t] = -1;
                continue;
            }
            if (nextMusicalTrack < kMaxVirtualTracks) {
                rawToMusical[t] = static_cast<int16_t>(nextMusicalTrack);
                out.trackIsDrum[nextMusicalTrack] =
                    (rawTrackTotalNotes[t] > 0 && rawTrackDrumNotes[t] * 2 >= rawTrackTotalNotes[t]);
                out.trackNames[nextMusicalTrack] = rawTrackNames[t];
                ++nextMusicalTrack;
            } else {
                rawToMusical[t] = static_cast<int16_t>(kMaxVirtualTracks - 1);
            }
        }
    } else {
        for (int ch = 0; ch < 16; ++ch) {
            if (!smf0ChannelHasNotes[ch]) continue;
            if (nextMusicalTrack < kMaxVirtualTracks) {
                smf0ChanToMusical[ch] = static_cast<int16_t>(nextMusicalTrack);
                out.trackIsDrum[nextMusicalTrack] = (ch == 9);
                ++nextMusicalTrack;
            }
        }
    }
    out.musicalTrackCount = nextMusicalTrack;

    // Assign musicalTrack to each event
    for (auto& ev : rawEvents) {
        if (ev.type == TML_SET_TEMPO || ev.type == kSmfMetaTimeSignature) {
            ev.musicalTrack = -1;
        } else if (numTracks > 1) {
            if (ev.rawTrack >= 0 && ev.rawTrack < static_cast<int16_t>(numTracks)) {
                ev.musicalTrack = rawToMusical[ev.rawTrack];
            }
        } else {
            ev.musicalTrack = smf0ChanToMusical[ev.origChannel & 0x0Fu];
        }
    }

    // Sort stably by (tick, meta tempo/time-sig first, rawTrack)
    std::stable_sort(rawEvents.begin(), rawEvents.end(), [](const SmfEvent& a, const SmfEvent& b) {
        if (a.tick != b.tick) return a.tick < b.tick;
        const bool aMeta = (a.type == TML_SET_TEMPO || a.type == kSmfMetaTimeSignature);
        const bool bMeta = (b.type == TML_SET_TEMPO || b.type == kSmfMetaTimeSignature);
        if (aMeta != bMeta) return aMeta;
        return a.rawTrack < b.rawTrack;
    });

    // Convert ticks to exact milliseconds using tempo events
    double currentMs = 0.0;
    uint32_t lastTick = 0;
    double msPerTick = 500.0 / static_cast<double>(out.division);  // default 120 BPM
    uint32_t maxTick = 0;

    for (auto& ev : rawEvents) {
        if (ev.tick > lastTick) {
            currentMs += static_cast<double>(ev.tick - lastTick) * msPerTick;
            lastTick = ev.tick;
        }
        ev.timeMs = currentMs;
        if (ev.tick > maxTick) maxTick = ev.tick;
        if (ev.type == TML_SET_TEMPO && ev.tempoUsPerQuarter > 0) {
            msPerTick = static_cast<double>(ev.tempoUsPerQuarter) /
                        (1000.0 * static_cast<double>(out.division));
        }
    }

    out.durationMs = static_cast<int64_t>(currentMs);
    out.durationTicks = static_cast<int64_t>(maxTick);
    out.events = std::move(rawEvents);
    return true;
}

}  // namespace ostinati
