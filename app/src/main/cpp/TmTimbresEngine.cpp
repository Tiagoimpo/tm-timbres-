// Adicione logo após stopAudio() no TmTimbresEngine.cpp, e atualize startAudio() assim:
bool TmTimbresEngine::startAudio() {
    if (stream_) {
        oboe::StreamState st = stream_->getState();
        if (st == oboe::StreamState::Started || st == oboe::StreamState::Open) {
            return true;
        }
    }

    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Exclusive)
        ->setFormat(oboe::AudioFormat::Float)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setUsage(oboe::Usage::Game)
        ->setDataCallback(this)
        ->setErrorCallback(this);

    if (targetDeviceId_ > 0) {
        builder.setDeviceId(targetDeviceId_);
    }

    oboe::Result result = builder.openStream(stream_);
    if (result != oboe::Result::OK || !stream_) {
        builder.setSharingMode(oboe::SharingMode::Shared);
        result = builder.openStream(stream_);
    }
    if (result != oboe::Result::OK || !stream_) {
        stream_.reset();
        return false;
    }

    const int32_t burst = stream_->getFramesPerBurst();
    if (burst > 0) {
        const int32_t desired = burst * std::clamp(bufferBursts_, 1, 8);
        stream_->setBufferSizeInFrames(std::min(desired, stream_->getBufferCapacityInFrames()));
    }

    sampleRate_ = stream_->getSampleRate() > 0 ? stream_->getSampleRate() : 48000;
    if (audioThreadSf_) {
        tsf_set_output(audioThreadSf_, TSF_STEREO_INTERLEAVED, sampleRate_, 0.0f);
    }
    for (int i = 0; i < kMaxLayers; ++i) {
        if (layers_[i].sf) {
            tsf_set_output(layers_[i].sf, TSF_STEREO_INTERLEAVED, sampleRate_, 0.0f);
        }
    }

    result = stream_->requestStart();
    if (result != oboe::Result::OK) {
        stream_->close();
        stream_.reset();
        return false;
    }
    return true;
}

bool TmTimbresEngine::setAudioOutputConfig(int32_t deviceId, int32_t bufferBursts) {
    targetDeviceId_ = deviceId;
    bufferBursts_ = std::clamp(bufferBursts, 1, 8);
    stopAudio();
    return startAudio();
}

float TmTimbresEngine::getEstimatedLatencyMs() const {
    if (!stream_ || sampleRate_ <= 0) return 0.0f;
    const int32_t buf = stream_->getBufferSizeInFrames();
    return (static_cast<float>(buf) * 1000.0f) / static_cast<float>(sampleRate_);
}
