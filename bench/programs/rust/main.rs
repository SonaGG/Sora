use std::time::Instant;

fn sieve() -> i64 {
    let limit = 4_000_000usize;
    let mut composite = vec![false; limit + 1];
    let mut sum = 0i64;
    for candidate in 2..=limit {
        if composite[candidate] {
            continue;
        }
        sum += candidate as i64;
        let mut multiple = candidate * candidate;
        while multiple <= limit {
            composite[multiple] = true;
            multiple += candidate;
        }
    }
    sum
}

struct Body {
    position: [f64; 3],
    velocity: [f64; 3],
    mass: f64,
}

fn advance(bodies: &mut [Box<Body>], step: f64) {
    for index in 0..bodies.len() {
        let (head, tail) = bodies.split_at_mut(index + 1);
        let first = &mut head[index];
        for second in tail {
            let x = first.position[0] - second.position[0];
            let y = first.position[1] - second.position[1];
            let z = first.position[2] - second.position[2];
            let squared = x * x + y * y + z * z + 0.01;
            let magnitude = step / (squared * squared.sqrt());
            first.velocity[0] -= x * second.mass * magnitude;
            first.velocity[1] -= y * second.mass * magnitude;
            first.velocity[2] -= z * second.mass * magnitude;
            second.velocity[0] += x * first.mass * magnitude;
            second.velocity[1] += y * first.mass * magnitude;
            second.velocity[2] += z * first.mass * magnitude;
        }
    }
    for body in bodies {
        for axis in 0..3 {
            body.position[axis] += step * body.velocity[axis];
        }
    }
}

fn nbody() -> i64 {
    let mut bodies: Vec<Box<Body>> = (0..5)
        .map(|index| {
            let p = index as f64 + 1.0;
            Box::new(Body { position: [p, p * 0.5, -p], velocity: [0.1 * p, -0.05 * p, 0.02 * p], mass: 1.0 / p })
        })
        .collect();
    for _ in 0..200_000 {
        advance(&mut bodies, 0.001);
    }
    let mut sum = 0.0f64;
    for body in &bodies {
        sum += body.position[0] + body.position[1] + body.position[2];
    }
    sum.to_bits() as i64
}

fn matmul() -> i64 {
    let size = 300;
    let left: Vec<f64> = (0..size * size).map(|index| (index % 7) as f64).collect();
    let right: Vec<f64> = (0..size * size).map(|index| (index % 5) as f64).collect();
    let mut result = vec![0.0f64; size * size];
    for row in 0..size {
        for inner in 0..size {
            let factor = left[row * size + inner];
            let source = &right[inner * size..(inner + 1) * size];
            for (target, value) in result[row * size..(row + 1) * size].iter_mut().zip(source) {
                *target += factor * value;
            }
        }
    }
    let mut sum = 0.0f64;
    for value in &result {
        sum += value;
    }
    sum.to_bits() as i64
}

struct Tree {
    left: Option<Box<Tree>>,
    right: Option<Box<Tree>>,
}

impl Tree {
    fn create(depth: i32) -> Box<Tree> {
        if depth == 0 {
            return Box::new(Tree { left: None, right: None });
        }
        Box::new(Tree { left: Some(Tree::create(depth - 1)), right: Some(Tree::create(depth - 1)) })
    }

    fn count(&self) -> i64 {
        1 + self.left.as_ref().map_or(0, |tree| tree.count()) + self.right.as_ref().map_or(0, |tree| tree.count())
    }
}

fn trees() -> i64 {
    let retained = Tree::create(16);
    let mut sum = 0;
    for _ in 0..64 {
        sum += Tree::create(14).count();
    }
    sum + retained.count()
}

trait Shape {
    fn area(&self) -> i64;
}
struct Square(i64);
struct Rectangle(i64, i64);
struct Triangle(i64, i64);
impl Shape for Square {
    fn area(&self) -> i64 {
        self.0.wrapping_mul(self.0)
    }
}
impl Shape for Rectangle {
    fn area(&self) -> i64 {
        self.0.wrapping_mul(self.1)
    }
}
impl Shape for Triangle {
    fn area(&self) -> i64 {
        self.0.wrapping_mul(self.1) / 2
    }
}

fn shapes() -> i64 {
    let items: Vec<Box<dyn Shape>> = (0..1000i64)
        .map(|index| -> Box<dyn Shape> {
            match index * 7 % 3 {
                0 => Box::new(Square(index)),
                1 => Box::new(Rectangle(index, index + 1)),
                _ => Box::new(Triangle(index, index + 2)),
            }
        })
        .collect();
    let mut sum = 0i64;
    for round in 0..10_000i64 {
        for item in &items {
            sum = sum.wrapping_add(item.area() ^ round);
        }
    }
    sum
}

fn main() {
    let arguments: Vec<String> = std::env::args().collect();
    let program: fn() -> i64 = match arguments[1].as_str() {
        "sieve" => sieve,
        "nbody" => nbody,
        "matmul" => matmul,
        "trees" => trees,
        _ => shapes,
    };
    for _ in 0..arguments[2].parse::<i32>().unwrap() {
        let start = Instant::now();
        let checksum = program();
        println!("{} {}", start.elapsed().as_nanos(), checksum);
    }
}
