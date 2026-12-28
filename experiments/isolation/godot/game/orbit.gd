extends Node2D

const CENTER := Vector2(180, 320)
const RADIUS := 108.0
var angle := 0.0
var hits := 0
var direction := 1

func _ready() -> void:
    if DisplayServer.get_name() == "headless":
        attempt(CENTER)
        assert(hits == 0)
        attempt(target())
        assert(hits == 1 and direction == -1)
        print("ORBIT_SELFTEST_OK")

func target() -> Vector2:
    return CENTER + Vector2.from_angle(angle) * RADIUS

func attempt(point: Vector2) -> void:
    if point.distance_to(target()) <= 27.0:
        hits += 1
        direction *= -1
        angle += PI * 0.75

func _process(delta: float) -> void:
    angle += direction * delta * (0.8 + 0.07 * mini(hits, 15))
    queue_redraw()

func _input(event: InputEvent) -> void:
    if event is InputEventScreenTouch and event.pressed:
        attempt(event.position)
    elif event is InputEventMouseButton and event.pressed and event.button_index == MOUSE_BUTTON_LEFT:
        attempt(event.position)

func _draw() -> void:
    draw_arc(CENTER, RADIUS, 0.0, TAU, 96, Color("436388"), 3.0, true)
    draw_circle(target(), 27.0, Color("ffb563"))
    draw_circle(target(), 13.0, Color("fff1c7"))
    draw_string(ThemeDB.fallback_font, Vector2(0, 105), "ORBIT TAP", HORIZONTAL_ALIGNMENT_CENTER, 360, 25)
    draw_string(ThemeDB.fallback_font, Vector2(0, 335), str(hits), HORIZONTAL_ALIGNMENT_CENTER, 360, 42)
    draw_string(ThemeDB.fallback_font, Vector2(0, 534), "Tap the moving circle", HORIZONTAL_ALIGNMENT_CENTER, 360, 18)
