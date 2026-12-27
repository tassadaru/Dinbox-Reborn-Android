package dinboxfix;
/** Every Player.Listener method, empty (the bundled Media3 has no default methods). */
abstract class PhoneEvents implements androidx.media3.common.Player.Listener {
    @Override public void onAudioAttributesChanged(androidx.media3.common.AudioAttributes a0) { }
    @Override public void onAudioSessionIdChanged(int a0) { }
    @Override public void onAvailableCommandsChanged(androidx.media3.common.Player.Commands a0) { }
    @Override public void onCues(androidx.media3.common.text.CueGroup a0) { }
    @Override public void onCues(java.util.List a0) { }
    @Override public void onDeviceInfoChanged(androidx.media3.common.DeviceInfo a0) { }
    @Override public void onDeviceVolumeChanged(int a0, boolean a1) { }
    @Override public void onEvents(androidx.media3.common.Player a0, androidx.media3.common.Player.Events a1) { }
    @Override public void onIsLoadingChanged(boolean a0) { }
    @Override public void onIsPlayingChanged(boolean a0) { }
    @Override public void onLoadingChanged(boolean a0) { }
    @Override public void onMaxSeekToPreviousPositionChanged(long a0) { }
    @Override public void onMediaItemTransition(androidx.media3.common.MediaItem a0, int a1) { }
    @Override public void onMediaMetadataChanged(androidx.media3.common.MediaMetadata a0) { }
    @Override public void onMetadata(androidx.media3.common.Metadata a0) { }
    @Override public void onPlayWhenReadyChanged(boolean a0, int a1) { }
    @Override public void onPlaybackParametersChanged(androidx.media3.common.PlaybackParameters a0) { }
    @Override public void onPlaybackStateChanged(int a0) { }
    @Override public void onPlaybackSuppressionReasonChanged(int a0) { }
    @Override public void onPlayerError(androidx.media3.common.PlaybackException a0) { }
    @Override public void onPlayerErrorChanged(androidx.media3.common.PlaybackException a0) { }
    @Override public void onPlayerStateChanged(boolean a0, int a1) { }
    @Override public void onPlaylistMetadataChanged(androidx.media3.common.MediaMetadata a0) { }
    @Override public void onPositionDiscontinuity(int a0) { }
    @Override public void onPositionDiscontinuity(androidx.media3.common.Player.PositionInfo a0, androidx.media3.common.Player.PositionInfo a1, int a2) { }
    @Override public void onRenderedFirstFrame() { }
    @Override public void onRepeatModeChanged(int a0) { }
    @Override public void onSeekBackIncrementChanged(long a0) { }
    @Override public void onSeekForwardIncrementChanged(long a0) { }
    @Override public void onShuffleModeEnabledChanged(boolean a0) { }
    @Override public void onSkipSilenceEnabledChanged(boolean a0) { }
    @Override public void onSurfaceSizeChanged(int a0, int a1) { }
    @Override public void onTimelineChanged(androidx.media3.common.Timeline a0, int a1) { }
    @Override public void onTrackSelectionParametersChanged(androidx.media3.common.TrackSelectionParameters a0) { }
    @Override public void onTracksChanged(androidx.media3.common.Tracks a0) { }
    @Override public void onVideoSizeChanged(androidx.media3.common.VideoSize a0) { }
    @Override public void onVolumeChanged(float a0) { }
}
