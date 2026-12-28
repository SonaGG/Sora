#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <memory>
#include <vector>

static int64_t sieve() {
    const int limit = 4000000;
    std::vector<uint8_t> composite(limit + 1);
    int64_t sum = 0;
    for (int candidate = 2; candidate <= limit; ++candidate) {
        if (composite[candidate]) continue;
        sum += candidate;
        for (int64_t multiple = int64_t{candidate} * candidate; multiple <= limit; multiple += candidate) composite[multiple] = 1;
    }
    return sum;
}

struct Body {
    double x, y, z, velocityX, velocityY, velocityZ, mass;
};

static void advance(std::vector<std::unique_ptr<Body>>& bodies, double step) {
    for (size_t index = 0; index < bodies.size(); ++index) {
        auto& first = *bodies[index];
        for (size_t other = index + 1; other < bodies.size(); ++other) {
            auto& second = *bodies[other];
            double x = first.x - second.x, y = first.y - second.y, z = first.z - second.z;
            double squared = x * x + y * y + z * z + 0.01;
            double magnitude = step / (squared * std::sqrt(squared));
            first.velocityX -= x * second.mass * magnitude;
            first.velocityY -= y * second.mass * magnitude;
            first.velocityZ -= z * second.mass * magnitude;
            second.velocityX += x * first.mass * magnitude;
            second.velocityY += y * first.mass * magnitude;
            second.velocityZ += z * first.mass * magnitude;
        }
    }
    for (auto& body : bodies) {
        body->x += step * body->velocityX;
        body->y += step * body->velocityY;
        body->z += step * body->velocityZ;
    }
}

static int64_t nbody() {
    std::vector<std::unique_ptr<Body>> bodies;
    for (int index = 0; index < 5; ++index) {
        double p = index + 1.0;
        bodies.push_back(std::make_unique<Body>(Body{p, p * 0.5, -p, 0.1 * p, -0.05 * p, 0.02 * p, 1.0 / p}));
    }
    for (int step = 0; step < 200000; ++step) advance(bodies, 0.001);
    double sum = 0;
    for (auto& body : bodies) sum += body->x + body->y + body->z;
    return __builtin_bit_cast(int64_t, sum);
}

static int64_t matmul() {
    const int size = 300;
    std::vector<double> left(size * size), right(size * size), result(size * size);
    for (int index = 0; index < size * size; ++index) left[index] = index % 7, right[index] = index % 5;
    for (int row = 0; row < size; ++row)
        for (int inner = 0; inner < size; ++inner) {
            double factor = left[row * size + inner];
            for (int column = 0; column < size; ++column) result[row * size + column] += factor * right[inner * size + column];
        }
    double sum = 0;
    for (double value : result) sum += value;
    return __builtin_bit_cast(int64_t, sum);
}

struct Tree {
    std::unique_ptr<Tree> left, right;
    int64_t count() const { return 1 + (left ? left->count() : 0) + (right ? right->count() : 0); }
    static std::unique_ptr<Tree> create(int depth) {
        auto tree = std::make_unique<Tree>();
        if (depth) tree->left = create(depth - 1), tree->right = create(depth - 1);
        return tree;
    }
};

static int64_t trees() {
    auto retained = Tree::create(16);
    int64_t sum = 0;
    for (int round = 0; round < 64; ++round) sum += Tree::create(14)->count();
    return sum + retained->count();
}

struct Shape {
    virtual ~Shape() = default;
    virtual int64_t area() const = 0;
};
struct Square final : Shape {
    int64_t side;
    explicit Square(int64_t side) : side(side) {}
    int64_t area() const override { return side * side; }
};
struct Rectangle final : Shape {
    int64_t width, height;
    Rectangle(int64_t width, int64_t height) : width(width), height(height) {}
    int64_t area() const override { return width * height; }
};
struct Triangle final : Shape {
    int64_t base, height;
    Triangle(int64_t base, int64_t height) : base(base), height(height) {}
    int64_t area() const override { return base * height / 2; }
};

static int64_t shapes() {
    std::vector<std::unique_ptr<Shape>> items;
    for (int64_t index = 0; index < 1000; ++index) {
        if (index * 7 % 3 == 0) items.push_back(std::make_unique<Square>(index));
        else if (index * 7 % 3 == 1) items.push_back(std::make_unique<Rectangle>(index, index + 1));
        else items.push_back(std::make_unique<Triangle>(index, index + 2));
    }
    int64_t sum = 0;
    for (int64_t round = 0; round < 10000; ++round)
        for (auto& item : items) sum += item->area() ^ round;
    return sum;
}

int main(int, char** arguments) {
    int64_t (*program)() = !strcmp(arguments[1], "sieve") ? sieve : !strcmp(arguments[1], "nbody") ? nbody
        : !strcmp(arguments[1], "matmul") ? matmul : !strcmp(arguments[1], "trees") ? trees : shapes;
    for (int run = atoi(arguments[2]); run > 0; --run) {
        auto start = std::chrono::steady_clock::now();
        auto checksum = program();
        auto elapsed = std::chrono::steady_clock::now() - start;
        printf("%lld %lld\n", static_cast<long long>(std::chrono::nanoseconds(elapsed).count()), static_cast<long long>(checksum));
    }
}
