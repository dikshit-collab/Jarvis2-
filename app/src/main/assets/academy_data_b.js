// Jarvis Academy: physics lessons (part 2 of 2)
window.ACADEMY = window.ACADEMY || { phases: [], lessons: [] };
ACADEMY.lessons = ACADEMY.lessons.concat([
 {
  "id": "B1",
  "phase": "B",
  "title": "Kinematics becomes trajectories",
  "minutes": 25,
  "jee": "Class 11 Kinematics: equations of motion, projectiles",
  "story": "Your class already teaches the maths of every rocket flight. This lesson shows where.",
  "concept": [
   "For constant acceleration: v = u + a t,  s = u t + ½ a t²,  v² = u² + 2 a s.",
   "A rocket coasting upward with no drag decelerates at g. From the burnout speed v: extra height h = v² / (2g).",
   "Real flights reach lower, because drag also slows the rocket. That is why the Rocket Lab runs a step-by-step calculation with drag.",
   "A projectile fired at angle θ with speed u has range R = u² sin 2θ / g, and its maximum height is u² sin²θ / (2g)."
  ],
  "formula": "v² = u² + 2 a s          Range  R = u² sin(2θ) / g",
  "example": {
   "q": "A rocket burns out at 120 m/s at a height of 100 m. Ignore drag. How high does it go?",
   "steps": [
    "Extra height = v² / (2g) = 120² / (2 × 9.8) ≈ 735 m",
    "Total ≈ 835 m",
    "Real flights with drag go much lower."
   ],
   "a": "about 835 m with no drag. The Rocket Lab's number, with drag, is lower."
  },
  "tryit": {
   "label": "Open the Rocket Lab",
   "text": "In the DATA tab read 'Burnout' height and speed and the apogee. Work out the no-drag apogee with v²/(2g) and compare. How big is the difference?"
  },
  "quiz": [
   {
    "q": "A ball is thrown up at 20 m/s (take g = 10). The maximum height is:",
    "options": [
     "10 m",
     "20 m",
     "40 m",
     "2 m"
    ],
    "answer": 1,
    "why": "h = v² / (2g) = 400 / 20 = 20 m."
   },
   {
    "q": "How long does it take to reach the top?",
    "options": [
     "1 s",
     "2 s",
     "4 s",
     "20 s"
    ],
    "answer": 1,
    "why": "t = v / g = 20 / 10 = 2 s."
   },
   {
    "q": "Why is a real rocket's apogee lower than the no-drag estimate?",
    "options": [
     "Gravity is stronger",
     "Drag takes away speed",
     "The motor is weaker",
     "Air adds weight"
    ],
    "answer": 1,
    "why": "Drag keeps slowing the rocket all through the flight."
   }
  ],
  "practice": [
   {
    "q": "A stone is thrown up at 30 m/s (g = 10). For how long is it above 40 m?",
    "a": "2 s",
    "hint": "Solve 40 = 30 t − 5 t². The two times are 2 s and 4 s."
   },
   {
    "q": "A projectile is fired at 50 m/s at 30° above the horizontal (g = 10). Find the range.",
    "a": "about 216 m",
    "hint": "R = u² sin 2θ / g = 2500 × sin 60° / 10."
   }
  ],
  "recap": "v² = u² + 2as gives the no-drag height. Drag makes real flights lower."
 },
 {
  "id": "B2",
  "phase": "B",
  "title": "Newton's laws with changing mass",
  "minutes": 25,
  "jee": "Class 11 Laws of Motion: F = ma, F = dp/dt",
  "story": "A rocket gets lighter as it burns fuel. That makes its acceleration grow during the burn.",
  "concept": [
   "Newton's second law in full form: net force = rate of change of momentum, F = dp/dt. For a constant mass this becomes F = m a.",
   "A rocket burns propellant, so its mass m falls during the burn.",
   "With the same thrust and a smaller mass, the acceleration gets bigger: a = T/m − g.",
   "That is why rockets accelerate more and more until burnout, and why the g-load peaks near the end of the burn."
  ],
  "formula": "a = T/m − g        (vertical flight, no drag)",
  "example": {
   "q": "A rocket of 1000 kg has 15 000 N of thrust. After it has burnt 200 kg of propellant, what is the acceleration? Compare with the start. (g = 9.8)",
   "steps": [
    "Start: a = 15000/1000 − 9.8 = 5.2 m/s²",
    "After burning 200 kg: m = 800 kg",
    "a = 15000/800 − 9.8 ≈ 8.95 m/s²"
   ],
   "a": "5.2 m/s² at the start, about 8.95 m/s² later"
  },
  "tryit": {
   "label": "Open the Rocket Lab",
   "text": "Look at 'Max G' in the DATA tab. Make the rocket heavier with the WEIGHT slider and see how Max G and the height change."
  },
  "quiz": [
   {
    "q": "With constant thrust, as propellant burns, the acceleration:",
    "options": [
     "Decreases",
     "Increases",
     "Stays the same",
     "Becomes zero"
    ],
    "answer": 1,
    "why": "The same force acts on a smaller mass."
   },
   {
    "q": "Which formula is the more general form of Newton's second law?",
    "options": [
     "F = m a only",
     "F = dp/dt",
     "F = m g",
     "F = v/t"
    ],
    "answer": 1,
    "why": "F = dp/dt also covers changing mass."
   },
   {
    "q": "A 2 kg object has a 30 N upward force on it (g = 10). Its acceleration is:",
    "options": [
     "5 m/s²",
     "10 m/s²",
     "15 m/s²",
     "20 m/s²"
    ],
    "answer": 0,
    "why": "Net force = 30 − 2×10 = 10 N, so a = 10 / 2 = 5 m/s²."
   }
  ],
  "practice": [
   {
    "q": "A 1000 kg rocket has 15 000 N thrust (g = 9.8). Find the acceleration at the start, and when its mass has dropped to 800 kg.",
    "a": "5.2 m/s² and about 8.95 m/s²",
    "hint": "a = T/m − g each time."
   },
   {
    "q": "A lift of mass 500 kg accelerates upward at 2 m/s² (g = 10). Find the tension in the cable.",
    "a": "6000 N",
    "hint": "T − m g = m a."
   }
  ],
  "recap": "The same thrust on a smaller mass means larger acceleration."
 },
 {
  "id": "B3",
  "phase": "B",
  "title": "Impulse and momentum",
  "minutes": 25,
  "jee": "Class 11 Laws of Motion / System of particles: impulse, momentum",
  "story": "A motor is, in the end, an impulse machine. It delivers a push over time.",
  "concept": [
   "Impulse J = F × Δt (or the area under the F–t graph) equals the change in momentum, Δp = m Δv.",
   "A motor's total impulse (N·s) tells you how much momentum it can give the rocket.",
   "In free space with a constant mass: Δv = I / m. On Earth, gravity takes away about g × t during the burn, and drag takes more.",
   "That is why a real model rocket's burnout speed is lower than the simple I/m estimate."
  ],
  "formula": "J = ∫ F dt = Δp = m Δv",
  "example": {
   "q": "A 10 N·s motor pushes a 0.05 kg rocket. Estimate the speed gained, ignoring gravity and drag.",
   "steps": [
    "Δv = I / m = 10 / 0.05 = 200 m/s",
    "With gravity over a 1.6 s burn: subtract about g × t = 16 m/s",
    "The real value is lower still (drag, and mass changes)."
   ],
   "a": "about 200 m/s ideal"
  },
  "tryit": {
   "label": "Open the Rocket Lab",
   "text": "Look at the burnout speed in the DATA tab for the C6. Compare it with the ideal I/m. Why is it lower?"
  },
  "quiz": [
   {
    "q": "Impulse equals:",
    "options": [
     "Force × distance",
     "Change in momentum",
     "Mass × speed squared",
     "Power × time"
    ],
    "answer": 1,
    "why": "Impulse–momentum theorem: J = Δp."
   },
   {
    "q": "The area under a force–time graph is:",
    "options": [
     "Work",
     "Impulse",
     "Power",
     "Pressure"
    ],
    "answer": 1,
    "why": "Area of F against t gives ∫F dt, which is impulse."
   },
   {
    "q": "A 0.2 kg ball hits a wall at 10 m/s and rebounds at 6 m/s. The impulse is:",
    "options": [
     "0.8 N·s",
     "1.6 N·s",
     "3.2 N·s",
     "4 N·s"
    ],
    "answer": 2,
    "why": "Δp = 0.2 × (10 − (−6)) = 0.2 × 16 = 3.2 N·s."
   }
  ],
  "practice": [
   {
    "q": "A 0.2 kg ball hits a wall at 10 m/s and rebounds at 6 m/s. Find the impulse on the ball.",
    "a": "3.2 N·s",
    "hint": "Take the rebound direction as opposite: Δv = 16 m/s."
   },
   {
    "q": "A motor gives an average 8 N for 0.5 s to a 0.04 kg rocket in free space. Find the speed gained.",
    "a": "100 m/s",
    "hint": "Δv = F t / m = 4 / 0.04."
   }
  ],
  "recap": "Impulse equals change in momentum. A bigger motor class means more impulse."
 },
 {
  "id": "B4",
  "phase": "B",
  "title": "The rocket equation",
  "minutes": 30,
  "jee": "Class 11 momentum conservation + calculus (logarithms, integration)",
  "story": "This is THE equation of rocketry. With one line of calculus it tells you how fast a rocket can go.",
  "concept": [
   "In a very short time dt, the rocket (mass m) throws out a little mass dm at speed vₑ relative to the rocket. Momentum conservation gives m dv = −vₑ dm (dm is the loss of mass).",
   "Divide by m and integrate from the start mass m₀ to the final mass m_f:  Δv = vₑ ln(m₀ / m_f).",
   "Δv depends on two things only: the exhaust speed vₑ and the MASS RATIO m₀ / m_f. The thrust level does not appear.",
   "Because of the logarithm, getting a lot more Δv by just adding more fuel is very expensive. That is why big rockets drop empty stages: it raises the effective mass ratio."
  ],
  "formula": "Δv = vₑ · ln( m₀ / m_f )",
  "example": {
   "q": "A rocket has vₑ = 2500 m/s and starts with 3 times its final mass. Find the Δv.",
   "steps": [
    "Δv = 2500 × ln 3",
    "ln 3 ≈ 1.0986",
    "Δv ≈ 2746 m/s"
   ],
   "a": "about 2.75 km/s"
  },
  "tryit": {
   "label": "Open the Rocket Lab",
   "text": "Use the simple rocket equation idea on the model: a lighter rocket with the same motor gets more Δv. Lower the WEIGHT slider and see the burnout speed rise."
  },
  "quiz": [
   {
    "q": "If the exhaust speed doubles with the same mass ratio, Δv:",
    "options": [
     "Stays the same",
     "Doubles",
     "Quadruples",
     "Halves"
    ],
    "answer": 1,
    "why": "Δv is directly proportional to vₑ."
   },
   {
    "q": "If m₀ / m_f = 1 (no fuel used), Δv is:",
    "options": [
     "Infinite",
     "vₑ",
     "0",
     "−vₑ"
    ],
    "answer": 2,
    "why": "ln 1 = 0."
   },
   {
    "q": "vₑ = 3000 m/s and m₀ / m_f = e (about 2.718). Δv is:",
    "options": [
     "3000 m/s",
     "8154 m/s",
     "1000 m/s",
     "300 m/s"
    ],
    "answer": 0,
    "why": "ln e = 1, so Δv = 3000 m/s."
   }
  ],
  "practice": [
   {
    "q": "A rocket ejects gas at 2000 m/s relative to itself. Its mass goes from 1000 kg to 400 kg. Find the Δv.",
    "a": "about 1833 m/s",
    "hint": "Δv = 2000 × ln(2.5)."
   },
   {
    "q": "What mass ratio is needed for Δv = 2000 m/s with vₑ = 2000 m/s?",
    "a": "e ≈ 2.72",
    "hint": "ln(ratio) = Δv / vₑ = 1."
   }
  ],
  "recap": "Δv = vₑ ln(m₀/m_f). More exhaust speed or a bigger mass ratio means more Δv."
 }
]);
