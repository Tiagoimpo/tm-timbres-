#pragma once

#include <atomic>
#include <cstddef>
#include <type_traits>
#include <utility>

// Fila circular Lock-Free SPSC (Single Producer, Single Consumer).
// Requer no maximo uma thread chamando push() e uma thread chamando pop().
template <typename T, size_t Capacity>
class LockFreeAudioQueue {
    static_assert(Capacity >= 2, "LockFreeAudioQueue requires Capacity >= 2");
    static_assert(std::is_default_constructible_v<T>, "LockFreeAudioQueue requires default-constructible T");

public:
    LockFreeAudioQueue() noexcept = default;
    LockFreeAudioQueue(const LockFreeAudioQueue&) = delete;
    LockFreeAudioQueue& operator=(const LockFreeAudioQueue&) = delete;

    bool push(const T& item) noexcept(std::is_nothrow_copy_assignable_v<T>) {
        const size_t currentWrite = writeIndex_.load(std::memory_order_relaxed);
        const size_t nextWrite = (currentWrite + 1) % Capacity;
        if (nextWrite == readIndex_.load(std::memory_order_acquire)) {
            return false;
        }
        buffer_[currentWrite] = item;
        writeIndex_.store(nextWrite, std::memory_order_release);
        return true;
    }

    bool push(T&& item) noexcept(std::is_nothrow_move_assignable_v<T>) {
        const size_t currentWrite = writeIndex_.load(std::memory_order_relaxed);
        const size_t nextWrite = (currentWrite + 1) % Capacity;
        if (nextWrite == readIndex_.load(std::memory_order_acquire)) {
            return false;
        }
        buffer_[currentWrite] = std::move(item);
        writeIndex_.store(nextWrite, std::memory_order_release);
        return true;
    }

    bool pop(T& item) noexcept(std::is_nothrow_move_assignable_v<T>) {
        const size_t currentRead = readIndex_.load(std::memory_order_relaxed);
        if (currentRead == writeIndex_.load(std::memory_order_acquire)) {
            return false;
        }
        item = std::move(buffer_[currentRead]);
        readIndex_.store((currentRead + 1) % Capacity, std::memory_order_release);
        return true;
    }

    bool isEmpty() const noexcept {
        return readIndex_.load(std::memory_order_acquire) ==
               writeIndex_.load(std::memory_order_acquire);
    }

    static constexpr size_t maxCapacity() noexcept {
        return Capacity - 1;
    }

private:
    T buffer_[Capacity]{};
    alignas(64) std::atomic<size_t> writeIndex_{0};
    alignas(64) std::atomic<size_t> readIndex_{0};
};
