extends Node2D

const CENTER := Vector2(180, 320)
const RADIUS := 108.0
var angle := 0.0
var hits := 0
var modes: Object
var radius := 0
var slot := ""
var moving := false
var presses := 0
var store := ""
var direction := 1

func _ready() -> void:
    if DisplayServer.get_name() == "headless":
        radius = 27
        attempt(CENTER)
        assert(hits == 0)
        attempt(target())
        assert(hits == 1 and direction == -1)
        print("ORBIT_SELFTEST_OK")
        return
    if not Engine.has_singleton("OrbitModes"):
        push_error("Missing OrbitModes")
        get_tree().quit()
        return
    modes = Engine.get_singleton("OrbitModes")


func open_slot(value: int) -> void:
    if not [20, 27, 28, 36].has(value):
        return
    store = modes.selectedSlot()
    slot = store.get_slice("_", 0)
    if not ["original","A","B","C","D"].has(slot):
        get_tree().quit()
        return
    var save := ConfigFile.new()
    var path := "user://orbit_" + store + ".cfg"
    if FileAccess.file_exists(path):
        if save.load(path) != OK:
            get_tree().quit()
            return
        hits = save.get_value("orbit", "hits", 0)
    radius = value
    var point := get_viewport().get_screen_transform() * target()
    var edge := get_viewport().get_screen_transform() * (target() + Vector2(0,34))
    print("ORBIT_READY %s %d %d %d %d %d %d" % [slot,radius,hits,point.x,point.y,edge.x,edge.y])

func target() -> Vector2:
    return CENTER + Vector2.from_angle(angle) * RADIUS

func attempt(point: Vector2) -> void:
    if radius == 0:
        return
    presses += 1
    var distance := point.distance_to(target())
    if distance <= radius:
        if slot != "":
            var save := ConfigFile.new()
            save.set_value("orbit", "hits", hits + 1)
            if save.save("user://orbit_" + store + ".cfg") != OK:
                push_error("Score write failed")
                return
        moving = true
        hits += 1
        direction *= -1
        angle += PI * 0.75
    print("ORBIT_RESULT %s %d %d %d %d %d" % [slot,presses,hits,point.x,point.y,roundi(distance)])

func _process(delta: float) -> void:
    if radius == 0:
        if modes != null:
            open_slot(modes.selectedRadius())
        return
    if moving:
        angle += direction * delta * (0.8 + 0.07 * mini(hits, 15))
    queue_redraw()

func _input(event: InputEvent) -> void:
    if radius == 0:
        return
    if event is InputEventScreenTouch and event.pressed:
        attempt(event.position)
    elif not OS.has_feature("android") and event is InputEventMouseButton and event.pressed and event.button_index == MOUSE_BUTTON_LEFT:
        attempt(event.position)

func _draw() -> void:
    if radius == 0:
        return
    draw_arc(CENTER, RADIUS, 0.0, TAU, 96, Color("436388"), 3.0, true)
    draw_circle(target(), radius, Color("ffb563"))
    draw_circle(target(), 13.0, Color("fff1c7"))
    draw_string(ThemeDB.fallback_font, Vector2(0, 105), "ORBIT TAP", HORIZONTAL_ALIGNMENT_CENTER, 360, 25)
    draw_string(ThemeDB.fallback_font, Vector2(0, 335), str(hits), HORIZONTAL_ALIGNMENT_CENTER, 360, 42)
    draw_string(ThemeDB.fallback_font, Vector2(0, 534), "%s · r=%d" % [slot,radius], HORIZONTAL_ALIGNMENT_CENTER, 360, 18)
