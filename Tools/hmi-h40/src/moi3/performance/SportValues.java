package moi3.performance;

/**
 * Three rows with the highest values since the HMI started: boost, power and g-force. A car without one of them gets the nearest
 * value that it does have: relative boost for boost, engine speed for power or g-force.
 */
final class SportValues {
    static final SportValues NONE=new SportValues(new Row[]{new Row("tile.page.boost",Double.NaN,3,2,"bar",null),
        new Row("tile.page.power",Double.NaN,100,0,"kW",null),new Row("tile.page.gMeter",Double.NaN,1.2,2,"g",null)});
    static final SportValues NO_ENGINE=new SportValues(new Row[]{new Row("tile.page.engineSpeed",Double.NaN,7000,0,"rpm",null),
        new Row("tile.temperature.gearbox",Double.NaN,130,0,"\u00b0C",null),new Row("tile.temperature.coolant",Double.NaN,130,0,"\u00b0C",null)});
    /** The factory converts bar to the pressure unit of the car settings: 0 bar, 1 kPa, 2 psi. */
    private static final String[] UNITS={"bar","kPa","psi"};
    private static final double[] SCALE={1,100,14.50326};
    private static final int[] DECIMALS={2,0,1};
    final Row[] rows;
    private SportValues(Row[] rows){this.rows=rows;}

    static final class Row {
        final String label,unit;final double value,top,max;final int decimals;
        Row(String label,double value,double max,int decimals,String unit,SportValues before){
            this.label=label;this.value=value;this.max=max;this.decimals=decimals;this.unit=unit;
            double top=0;
            if(before!=null)for(Row row:before.rows)if(row.label.equals(label)&&row.unit.equals(unit))top=row.top;
            this.top=value>top?value:top;
        }
    }

    static SportValues read(CarReadings car,int unit,SportValues before){
        if(unit<0||unit>=UNITS.length)unit=0;
        boolean speed=false;
        Row[] rows=new Row[3];
        rows[0]=!car.hasBoost()&&car.hasRelativeBoost()?new Row("tile.page.relativeBoost",car.relativeBoost(),100,0,"%",before):
            new Row("tile.page.boost",car.boost()*SCALE[unit],car.maxBoost()*SCALE[unit],DECIMALS[unit],UNITS[unit],before);
        if(car.hasPower())rows[1]=new Row("tile.page.power",car.power(),car.maxPower(),0,"kW",before);
        else{speed=true;rows[1]=new Row("tile.page.engineSpeed",car.engineSpeed(),7000,0,"rpm",before);}
        rows[2]=car.hasG()||speed?new Row("tile.page.gMeter",car.g(),1.2,2,"g",before):new Row("tile.page.engineSpeed",car.engineSpeed(),7000,0,"rpm",before);
        return new SportValues(rows);
    }

    /** Engine speed, gearbox oil or else engine oil, and coolant. */
    static SportValues readEngine(CarReadings car,SportValues before){
        boolean oil=!car.hasGearboxOil()&&car.hasEngineOil();
        return new SportValues(new Row[]{new Row("tile.page.engineSpeed",car.engineSpeed(),7000,0,"rpm",before),
            temperature(oil?"tile.temperature.oil":"tile.temperature.gearbox",oil?car.engineOil():car.gearboxOil(),car.fahrenheit(),before),
            temperature("tile.temperature.coolant",car.coolant(),car.fahrenheit(),before)});
    }
    private static Row temperature(String label,double celsius,boolean fahrenheit,SportValues before){
        return fahrenheit?new Row(label,celsius*1.8+32,266,0,"\u00b0F",before):new Row(label,celsius,130,0,"\u00b0C",before);
    }

    void fill(ThemeData data){
        data.begin(ThemeData.ROWS3,3);
        for(int i=0;i<rows.length;i++){
            Row row=rows[i];
            ThemeData.Cell cell=data.cell(i);
            cell.label=TileText.text(row.label);
            cell.text=ThemeData.fixed(row.value,row.decimals,".");
            cell.unit=row.unit;
            cell.value=row.value;
            cell.min=0;
            cell.max=row.max;
            if(row.top>0){cell.peak=row.top;cell.note="max "+ThemeData.fixed(row.top,row.decimals,".");}
        }
    }
}
