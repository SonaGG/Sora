extern "C" {

using Handler = void (*)();
using ExitHandler = int (*)();

ExitHandler _onexit(ExitHandler handler);

int atexit(Handler handler) { return _onexit(reinterpret_cast<ExitHandler>(handler)) ? 0 : -1; }

}
