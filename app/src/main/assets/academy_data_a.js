// Jarvis Academy: the roadmap and the first lessons (part 1 of 2)
window.ACADEMY = window.ACADEMY || { phases: [], lessons: [] };
ACADEMY.phases = [
 {
  "id": "A",
  "name": "SPARK",
  "when": "Dec 2026 – Jan 2027",
  "goal": "Understand in plain words how a rocket flies, and play with it in the Rocket Lab.",
  "pace": "About 3 short lessons a week (20–25 minutes)."
 },
 {
  "id": "B",
  "name": "PHYSICS FOR ROCKETS",
  "when": "Feb 2027 onward, alongside Class 11",
  "goal": "Learn the physics behind rockets, side by side with your JEE syllabus.",
  "pace": "1 lesson a week, matched to what class is teaching."
 },
 {
  "id": "C",
  "name": "FIRST BUILD",
  "when": "Apr – Jun 2027 (summer after Class 11)",
  "goal": "Design, build and fly a small model rocket with an adult, and write your own flight simulator in Python.",
  "pace": "A project, about 4 to 5 hours a week.",
  "soon": [
   "Safety code and how to launch safely",
   "Reading a thrust curve",
   "Build a model rocket kit, then your own design",
   "Measure the real height and compare with Jarvis",
   "Python basics, then your own 1-D flight simulator"
  ]
 },
 {
  "id": "D",
  "name": "CLASS 12 LIGHT MODE",
  "when": "Jul 2027 until JEE",
  "goal": "Keep the curiosity alive with 2 short sessions a week. JEE comes first.",
  "pace": "2 sessions of 20 minutes. Paused near exams.",
  "soon": [
   "Orbits and gravitation",
   "Fluids, lift and the wing",
   "Thermodynamics of engines",
   "Python practice projects"
  ]
 },
 {
  "id": "E",
  "name": "COLLEGE ENGINEERING",
  "when": "After JEE",
  "goal": "Aerodynamics, propulsion, structures, flight mechanics, orbits and control systems.",
  "pace": "Planned together when you get there.",
  "soon": [
   "Aerodynamics",
   "Propulsion",
   "Structures and materials",
   "Flight mechanics and orbits",
   "Control systems"
  ]
 }
];
ACADEMY.lessons = ACADEMY.lessons.concat([
 {
  "id": "A1",
  "phase": "A",
  "title": "What is a rocket?",
  "minutes": 20,
  "jee": "Laws of Motion: Newton's third law, momentum",
  "story": "In the movies, Tony's boots blast downward and he shoots up. Nothing outside is pushing him. He throws something away fast, and it pushes him back. That one idea is a rocket.",
  "concept": [
   "A rocket throws mass (hot gas) backward at very high speed.",
   "Newton's third law: when the rocket pushes the gas backward, the gas pushes the rocket forward with an equal force. That force is called THRUST.",
   "It works in space too. The rocket does not push against air. It pushes against its own exhaust.",
   "Try this at home: stand on a skateboard and throw a heavy ball forward. You roll backward. Same idea."
  ],
  "formula": "Thrust  F ≈ (mass of gas thrown per second) × (speed of the gas)      F ≈ ṁ · vₑ",
  "example": {
   "q": "A rocket throws out 0.5 kg of gas every second at 2000 m/s. What is the thrust?",
   "steps": [
    "F ≈ ṁ × vₑ",
    "F = 0.5 × 2000"
   ],
   "a": "1000 N"
  },
  "tryit": {
   "label": "Open the Rocket Lab",
   "text": "Open the DATA tab and note the 'Thrust / weight' number. Now pick the D12 motor in the MOTOR tab. What changes?"
  },
  "quiz": [
   {
    "q": "Why does a rocket work in empty space?",
    "options": [
     "It pushes against the air",
     "It pushes exhaust backward and the exhaust pushes it forward",
     "Gravity pulls it",
     "The Sun pushes it"
    ],
    "answer": 1,
    "why": "Thrust comes from throwing mass backward. No air is needed."
   },
   {
    "q": "Which law explains rocket thrust?",
    "options": [
     "Newton's first law",
     "Newton's second law only",
     "Newton's third law",
     "Ohm's law"
    ],
    "answer": 2,
    "why": "Every action has an equal and opposite reaction: gas goes back, rocket goes forward."
   },
   {
    "q": "A rocket ejects 2 kg of gas every second at 1500 m/s. About how much thrust?",
    "options": [
     "750 N",
     "1500 N",
     "3000 N",
     "3 N"
    ],
    "answer": 2,
    "why": "F ≈ ṁ × vₑ = 2 × 1500 = 3000 N."
   }
  ],
  "practice": [
   {
    "q": "An astronaut of mass 60 kg floats at rest and throws a 3 kg tool at 4 m/s. How fast does she move backward?",
    "a": "0.2 m/s",
    "hint": "Total momentum stays zero: 60 × v = 3 × 4."
   },
   {
    "q": "A 4 kg gun fires a 20 g bullet at 300 m/s. Find the recoil speed of the gun.",
    "a": "1.5 m/s",
    "hint": "Momentum: 4 × v = 0.02 × 300."
   }
  ],
  "recap": "A rocket throws mass backward. The push-back is thrust."
 },
 {
  "id": "A2",
  "phase": "A",
  "title": "The forces on a rocket",
  "minutes": 22,
  "jee": "Laws of Motion: F = ma, free-body diagrams",
  "story": "Every flight is a tug of war between forces. The rocket lifts off only when one side wins.",
  "concept": [
   "Three forces matter for a rocket going straight up: THRUST (up), WEIGHT = m × g (down) and DRAG (down, against the motion).",
   "Net force = Thrust − Weight − Drag. Then acceleration a = net force ÷ mass (Newton's second law).",
   "To leave the ground, thrust must be bigger than weight.",
   "Thrust-to-weight ratio = thrust ÷ weight. Model rockets use about 5 or more, so they leave the launch rod fast and fly straight."
  ],
  "formula": "a = (T − m·g − D) / m          Thrust-to-weight = T / (m·g)",
  "example": {
   "q": "A 0.1 kg rocket has 5 N of thrust. Ignore drag. Find its acceleration and thrust-to-weight. (g = 9.8)",
   "steps": [
    "Weight = 0.1 × 9.8 = 0.98 N",
    "Net force = 5 − 0.98 = 4.02 N",
    "a = 4.02 / 0.1 ≈ 40 m/s² (about 4 g)",
    "Thrust-to-weight = 5 / 0.98 ≈ 5.1"
   ],
   "a": "a ≈ 40 m/s², thrust-to-weight ≈ 5.1"
  },
  "tryit": {
   "label": "Open the Rocket Lab",
   "text": "Change the WEIGHT slider and watch 'Thrust / weight' in the DATA tab. Find the weight where it falls below 5. What warning appears?"
  },
  "quiz": [
   {
    "q": "A rocket sits on the pad with the engine running, but does not move. What must be true?",
    "options": [
     "Thrust is less than weight",
     "Thrust is more than weight",
     "Drag is zero",
     "The rocket has no mass"
    ],
    "answer": 0,
    "why": "If thrust is not bigger than weight, the net force upward is zero or negative."
   },
   {
    "q": "A 0.5 kg rocket has 20 N of thrust (ignore drag, g = 9.8). Its acceleration is about:",
    "options": [
     "40 m/s²",
     "30 m/s²",
     "20 m/s²",
     "9.8 m/s²"
    ],
    "answer": 1,
    "why": "(20 − 0.5×9.8) / 0.5 = 15.1 / 0.5 ≈ 30 m/s²."
   },
   {
    "q": "A thrust-to-weight ratio of 5 means:",
    "options": [
     "Thrust is 5 N",
     "Thrust is five times the weight",
     "The rocket weighs 5 kg",
     "It flies 5 seconds"
    ],
    "answer": 1,
    "why": "It is a ratio: thrust divided by weight."
   }
  ],
  "practice": [
   {
    "q": "A 2000 kg rocket has a thrust of 30 000 N. Find the initial acceleration (g = 9.8).",
    "a": "5.2 m/s²",
    "hint": "a = (30000 − 2000×9.8) / 2000."
   },
   {
    "q": "With that acceleration (constant), how long to climb the first 100 m from rest?",
    "a": "about 6.2 s",
    "hint": "s = ½ a t², so t = √(2s/a)."
   }
  ],
  "recap": "Net force = thrust − weight − drag, and a = net force ÷ mass."
 },
 {
  "id": "A3",
  "phase": "A",
  "title": "Drag: the air fights back",
  "minutes": 22,
  "jee": "Laws of Motion; later Fluids",
  "story": "Stick your hand out of a moving car. At low speed it is easy. At high speed the air shoves it back hard. That shove is drag.",
  "concept": [
   "Drag is the force of the air against the rocket's motion. It grows with the SQUARE of the speed.",
   "It also depends on the frontal area (a thinner rocket has less drag) and on the shape. The shape is captured by a number called the drag coefficient, Cd. Smaller Cd is better.",
   "A smooth, pointed nose cone and a clean body give a smaller Cd. A rough surface, fat body or too many fins add drag.",
   "Doubling the speed makes drag 4 times bigger."
  ],
  "formula": "Drag  D = ½ · ρ · v² · Cd · A      (ρ = air density ≈ 1.2 kg/m³, A = frontal area)",
  "example": {
   "q": "A rocket 24.8 mm wide (A ≈ 4.8×10⁻⁴ m²), Cd = 0.5, moves at 50 m/s. Find the drag.",
   "steps": [
    "D = ½ × 1.2 × 50² × 0.5 × 0.00048",
    "D = 0.5 × 1.2 × 2500 × 0.5 × 0.00048",
    "D ≈ 0.36 N",
    "At 100 m/s: drag ≈ 1.45 N, four times more."
   ],
   "a": "about 0.36 N"
  },
  "tryit": {
   "label": "Open the Rocket Lab",
   "text": "Change the NOSE SHAPE chip between ogive and conical. Look at 'Drag (Cd)' in the DATA tab. Which gives the lower number?"
  },
  "quiz": [
   {
    "q": "If the speed doubles, the drag becomes:",
    "options": [
     "2 times",
     "4 times",
     "8 times",
     "The same"
    ],
    "answer": 1,
    "why": "Drag is proportional to v², so (2v)² = 4v²."
   },
   {
    "q": "Which change reduces drag the most?",
    "options": [
     "A smaller body diameter",
     "A heavier rocket",
     "A brighter paint",
     "A longer launch rod"
    ],
    "answer": 0,
    "why": "Less frontal area means less drag."
   },
   {
    "q": "Why do real flights reach lower than a no-air calculation?",
    "options": [
     "Gravity changes",
     "Drag takes energy away",
     "Thrust disappears",
     "Mass increases"
    ],
    "answer": 1,
    "why": "Drag works against the motion all the way up."
   }
  ],
  "practice": [
   {
    "q": "Drag on a skydiver follows D = k v² with k = 0.25 kg/m. Find the terminal speed for an 80 kg diver (g = 9.8).",
    "a": "56 m/s",
    "hint": "At terminal speed drag equals weight: k v² = m g."
   },
   {
    "q": "Drag is 2 N at 20 m/s. What is it at 60 m/s?",
    "a": "18 N",
    "hint": "Speed is 3 times, so drag is 3² = 9 times."
   }
  ],
  "recap": "Drag grows with speed squared. Shape and frontal area control it."
 },
 {
  "id": "A4",
  "phase": "A",
  "title": "Flying straight: CG and CP",
  "minutes": 25,
  "jee": "System of particles: centre of mass; torque",
  "story": "An arrow flies straight because of its feathers. If you took the feathers off, it would tumble. Rocket fins do the same job.",
  "concept": [
   "The CENTRE OF GRAVITY (CG) is the balance point of the rocket. You can find it by balancing the rocket on a finger.",
   "The CENTRE OF PRESSURE (CP) is the point where the air pushes sideways when the rocket points a little off course.",
   "For stability, the CP must be BEHIND the CG (nearer the tail). Then the air pushes the nose back on course, like a weather vane.",
   "Fins move the CP backward. Weight in the nose moves the CG forward.",
   "Stability margin = (distance between CP and CG) ÷ body diameter. It is measured in calibers. Aim for about 1 to 2."
  ],
  "formula": "Stability margin = (x_CP − x_CG) / d      (distances measured from the nose tip)",
  "example": {
   "q": "CP is 240 mm and CG is 200 mm from the nose tip. The body diameter is 25 mm. Find the margin.",
   "steps": [
    "Distance = 240 − 200 = 40 mm",
    "Margin = 40 / 25 = 1.6 calibers"
   ],
   "a": "1.6 calibers: stable"
  },
  "tryit": {
   "label": "Open the Rocket Lab",
   "text": "Look for the red CG ring and blue CP ring on the model. Now make the FIN HEIGHT very small. Watch the CP ring move and read the stability gauge. Then restore the fins."
  },
  "quiz": [
   {
    "q": "For a stable rocket, the CP must be:",
    "options": [
     "Ahead of the CG",
     "Behind the CG",
     "At the nose tip",
     "It does not matter"
    ],
    "answer": 1,
    "why": "Then a small tilt creates a force that turns the nose back on course."
   },
   {
    "q": "You add a weight in the nose. What happens to the CG and the stability?",
    "options": [
     "CG moves back, less stable",
     "CG moves forward, more stable",
     "Nothing changes",
     "CP moves forward"
    ],
    "answer": 1,
    "why": "A nose weight moves the balance point toward the nose, so the margin increases."
   },
   {
    "q": "What do bigger fins do?",
    "options": [
     "Move the CP backward",
     "Move the CG forward",
     "Remove drag",
     "Increase thrust"
    ],
    "answer": 0,
    "why": "Fins add area behind the CG, which pulls the CP toward the tail."
   }
  ],
  "practice": [
   {
    "q": "A 3 kg mass sits at x = 0 and a 1 kg mass at x = 40 cm. Find the centre of mass.",
    "a": "10 cm from the 3 kg mass",
    "hint": "x = (3×0 + 1×40) / 4."
   },
   {
    "q": "A nose of 0.5 kg is at x = 0 and the body of 1.5 kg at x = 40 cm. Where is the CG? How much extra mass at x = 0 would move it to 25 cm?",
    "a": "CG at 30 cm. Extra mass: 0.4 kg",
    "hint": "Use (1.5×40 + m×0) / (2 + m) = 25."
   }
  ],
  "recap": "Stable means CP behind CG. Fins move CP back, nose weight moves CG forward."
 },
 {
  "id": "A5",
  "phase": "A",
  "title": "The parts of a rocket",
  "minutes": 18,
  "jee": "Engineering vocabulary",
  "story": "Before you design something, you must know its parts and what each one is for.",
  "concept": [
   "NOSE CONE: cuts through the air. Its shape changes the drag.",
   "BODY TUBE: holds everything together and carries the parachute.",
   "FINS: keep the rocket straight (they move the CP backward).",
   "MOTOR and MOTOR MOUNT: make the thrust and hold the motor in place.",
   "RECOVERY (parachute or streamer): brings the rocket down gently so you can fly it again.",
   "LAUNCH LUG: a small ring that slides on the launch rod and guides the rocket for the first metre."
  ],
  "formula": null,
  "example": null,
  "tryit": {
   "label": "Open the Rocket Lab",
   "text": "Tap EXPLODE to separate the parts. Name each one. Then tap HOLO to see inside."
  },
  "quiz": [
   {
    "q": "Which part keeps the rocket flying straight?",
    "options": [
     "Nose cone",
     "Fins",
     "Launch lug",
     "Parachute"
    ],
    "answer": 1,
    "why": "Fins move the centre of pressure behind the centre of gravity."
   },
   {
    "q": "What does the motor produce?",
    "options": [
     "Lift",
     "Drag",
     "Thrust",
     "Weight"
    ],
    "answer": 2,
    "why": "The motor makes the thrust that pushes the rocket up."
   },
   {
    "q": "What does the parachute do?",
    "options": [
     "Adds thrust",
     "Slows the fall",
     "Removes drag",
     "Moves the CP"
    ],
    "answer": 1,
    "why": "It brings the rocket down gently so it survives for the next flight."
   }
  ],
  "practice": [
   {
    "q": "You put a 50 g camera in the nose. Which way does the CG move, and what does that do to stability?",
    "a": "The CG moves toward the nose, so the stability margin goes up (but the rocket is heavier and flies lower).",
    "hint": "Think about where the extra weight is."
   }
  ],
  "recap": "Know the parts: nose, body, fins, motor, recovery, lug."
 },
 {
  "id": "A6",
  "phase": "A",
  "title": "How a model rocket motor works",
  "minutes": 22,
  "jee": "Impulse and momentum",
  "story": "A motor is a controlled fire in a tube. It makes hot gas, the gas rushes out of the nozzle, and the rocket goes the other way.",
  "concept": [
   "A model rocket motor is a sealed tube of solid propellant with a nozzle. When it burns, it makes hot gas that rushes out of the nozzle at high speed. That is the thrust.",
   "The thrust is not constant. It peaks early, then settles, then fades. The graph of thrust against time is called the thrust curve.",
   "TOTAL IMPULSE is the area under the thrust curve. It is roughly (average thrust) × (burn time), in newton-seconds.",
   "Motor letters (A, B, C, D ...) show total impulse. Each letter has about double the impulse of the one before.",
   "In a code like C6-5: C is the impulse class, 6 is the average thrust in newtons, and 5 is the delay in seconds before the parachute is pushed out.",
   "SAFETY: only use certified commercial motors from a proper shop. Never build, change or tamper with a motor. Fly with an adult, in an open field, following your country's model rocketry safety code."
  ],
  "formula": "Total impulse  I = ∫ F dt  ≈  F_average × burn time       (unit: N·s)",
  "example": {
   "q": "A C6 motor has about 10 N·s of total impulse and an average thrust of about 6 N. How long does it burn?",
   "steps": [
    "t = I / F_average",
    "t = 10 / 6 ≈ 1.7 s"
   ],
   "a": "about 1.7 s (the real C6 burns 1.6 s)"
  },
  "tryit": {
   "label": "Open the Rocket Lab",
   "text": "In the MOTOR tab, tap B6, C6 and D12 one after the other. Look at the bar chart. How much higher does each bigger motor go?"
  },
  "quiz": [
   {
    "q": "In the motor code C6-5, what does the 5 mean?",
    "options": [
     "Total impulse",
     "Average thrust",
     "Delay in seconds",
     "Burn time"
    ],
    "answer": 2,
    "why": "The last number is the delay before the ejection charge."
   },
   {
    "q": "Which motor has more total impulse?",
    "options": [
     "B6",
     "C6",
     "They are equal",
     "Cannot say"
    ],
    "answer": 1,
    "why": "C is the next class after B, with about double the impulse."
   },
   {
    "q": "A motor gives an average of 8 N for 0.5 s. Its total impulse is:",
    "options": [
     "16 N·s",
     "4 N·s",
     "8 N·s",
     "0.5 N·s"
    ],
    "answer": 1,
    "why": "I ≈ F × t = 8 × 0.5 = 4 N·s."
   }
  ],
  "practice": [
   {
    "q": "A triangular thrust pulse rises to 15 N and falls to 0 over 1 s. Find the total impulse.",
    "a": "7.5 N·s",
    "hint": "Area of a triangle = ½ × base × height."
   },
   {
    "q": "A 0.1 kg rocket gets an impulse of 5 N·s in free space. What speed does it reach?",
    "a": "50 m/s",
    "hint": "Impulse = change in momentum: 5 = 0.1 × v."
   }
  ],
  "recap": "Total impulse is the area under the thrust curve. Use certified motors only."
 },
 {
  "id": "A7",
  "phase": "A",
  "title": "The phases of a flight",
  "minutes": 22,
  "jee": "Kinematics: motion graphs",
  "story": "Every flight has a story with a start, a climax and an ending. Knowing the phases helps you read the numbers.",
  "concept": [
   "1. LIFTOFF: the rocket slides up the launch rod until it is fast enough for its fins to work.",
   "2. POWERED FLIGHT: the motor burns. Speed rises quickly.",
   "3. COAST: the motor is finished. Gravity and drag slow the rocket down while it keeps climbing.",
   "4. APOGEE: the top of the flight. The vertical speed is zero for an instant.",
   "5. RECOVERY: the ejection charge pushes the parachute out. It should fire near apogee, when the rocket is slow. The delay number of the motor should match the coast time."
  ],
  "formula": "Speed–time graph: it rises during the burn, then falls during the coast, reaching 0 at apogee.",
  "example": {
   "q": "A rocket reaches 40 m/s in 1 s of burn (assume constant acceleration), then coasts and slows at 10 m/s². Find the total height and time to apogee.",
   "steps": [
    "Burn height = average speed × time = 20 × 1 = 20 m",
    "Coast height = v² / (2a) = 1600 / 20 = 80 m",
    "Coast time = 40 / 10 = 4 s",
    "Total: 100 m, at 1 + 4 = 5 s"
   ],
   "a": "100 m at 5 s"
  },
  "tryit": {
   "label": "Open the Rocket Lab",
   "text": "Press LAUNCH. Watch the flame stop, then the coast, then the parachute at the top. In the DATA tab, find 'Best delay' and the coast time."
  },
  "quiz": [
   {
    "q": "At apogee, the vertical speed is:",
    "options": [
     "Maximum",
     "Zero",
     "Equal to burnout speed",
     "Negative"
    ],
    "answer": 1,
    "why": "The rocket stops going up for an instant before it falls."
   },
   {
    "q": "What happens if the parachute fires too early, while the rocket is still fast?",
    "options": [
     "Nothing",
     "It may be damaged or rip off",
     "The rocket goes higher",
     "Drag disappears"
    ],
    "answer": 1,
    "why": "Opening at high speed puts a big shock on the parachute and the cords."
   },
   {
    "q": "During the coast, the acceleration is:",
    "options": [
     "Upward",
     "Zero",
     "Downward (gravity plus drag)",
     "Equal to thrust"
    ],
    "answer": 2,
    "why": "The motor is off, so gravity and drag both slow the rocket."
   }
  ],
  "practice": [
   {
    "q": "A rocket speeds up from 0 to 40 m/s in 1 s, then decelerates at 10 m/s² until it stops. Find the maximum height.",
    "a": "100 m",
    "hint": "Add the burn distance and the coast distance."
   },
   {
    "q": "How long after launch does it reach apogee?",
    "a": "5 s",
    "hint": "1 s of burn plus the coast time 40 / 10."
   }
  ],
  "recap": "Liftoff, burn, coast, apogee, recovery. Match the delay to the coast."
 },
 {
  "id": "A8",
  "phase": "A",
  "title": "Design challenge #1",
  "minutes": 30,
  "jee": "Putting it all together",
  "story": "Now you design. Real engineers do this loop all the time: design, predict, check, improve.",
  "concept": [
   "YOUR MISSION: using the Rocket Lab, make a rocket that reaches at least 250 m with a C6 motor, with a stability margin between 1 and 2 calibers, and a thrust-to-weight of at least 5.",
   "Step 1: load the Alpha III example and read its numbers.",
   "Step 2: change one thing at a time (nose shape, fin height, weight). Write down what happened to height and stability.",
   "Step 3: try the same rocket with B6 and A8 and compare the bar chart.",
   "Step 4: tell Jarvis: 'Review my design.' He will check it with you and ask you questions.",
   "Remember: engineers change ONE thing at a time. Otherwise you cannot know what helped."
  ],
  "formula": null,
  "example": null,
  "tryit": {
   "label": "Open the Rocket Lab",
   "text": "Start the challenge. Note your best design's height and stability. Then ask Jarvis to review it."
  },
  "quiz": [
   {
    "q": "You add 20 g of nose weight to fix a marginal stability. What is the trade-off?",
    "options": [
     "It flies higher",
     "It flies a little lower, but is more stable",
     "Nothing changes",
     "Thrust increases"
    ],
    "answer": 1,
    "why": "More weight means less acceleration and a lower peak, but the CG moves forward."
   },
   {
    "q": "Why should you change one thing at a time?",
    "options": [
     "It is faster",
     "So you know which change caused the result",
     "The app requires it",
     "Fins break otherwise"
    ],
    "answer": 1,
    "why": "With several changes at once you cannot tell what helped or hurt."
   },
   {
    "q": "A design has stability margin 0.4 calibers. What do you do?",
    "options": [
     "Launch it",
     "Add nose weight or bigger fins first",
     "Use a bigger motor",
     "Remove the fins"
    ],
    "answer": 1,
    "why": "Below 1 caliber it is marginal. Fix stability before anything else."
   }
  ],
  "practice": [
   {
    "q": "Your design reaches 280 m but the stability margin is 0.8. You have two options: +15 g of nose weight, or fins 10 mm taller. Which do you try first, and what do you check afterwards?",
    "a": "Either can work. Change one only, then check stability (aim 1 to 2) and the new height.",
    "hint": "One change at a time."
   }
  ],
  "recap": "Design, predict, check, improve. One change at a time."
 }
]);
