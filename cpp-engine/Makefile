CXX := g++
CXXFLAGS := -std=c++17 -O2 -Wall -Wextra -Iinclude

all: triage_engine

triage_engine: src/triage_engine.cpp include/triage_engine.hpp
	$(CXX) $(CXXFLAGS) src/triage_engine.cpp -o triage_engine

test: tests/triage_engine_test.cpp src/triage_engine.cpp include/triage_engine.hpp
	$(CXX) $(CXXFLAGS) -DDHMS_TESTING tests/triage_engine_test.cpp src/triage_engine.cpp -o triage_engine_test
	./triage_engine_test

clean:
	rm -f triage_engine triage_engine.exe triage_engine_test triage_engine_test.exe
