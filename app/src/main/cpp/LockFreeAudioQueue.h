#pragma once

#include <atomic>
#include <cstddef>

template <typename T, size_t Capacity>
class LockFreeAudioQueue {
public:
    bool push(const T& item) {
        const size_t currentWrite = writeIndex_.load(std::memory_order_relaxed);
        const size_t nextWrite = (currentWrite + 1) % Capacity;
        if (nextWrite == readIndex_.load(std::memory_order_acquire)) {
            return false; // Fila cheia
        }
        buffer_[currentWrite] = item;
        writeIndex_.store(nextWrite, std::memory_order_release);
        return true;
    }

    bool pop(T& item) {
        const size_t currentRead = readIndex_.load(std::memory_order_relaxed);
        if (currentRead == writeIndex_.load(std::memory_order_acquire)) {
            return false; // Fila vazia
        }
        item = buffer_[currentRead];
        readIndex_.store((currentRead + 1) % Capacity, std::memory_order_release);
        return true;
    }

private:
    T buffer_[Capacity]{};
    std::atomic<size_t> writeIndex_{0};
    std::atomic<size_t> readIndex_{0};
};
